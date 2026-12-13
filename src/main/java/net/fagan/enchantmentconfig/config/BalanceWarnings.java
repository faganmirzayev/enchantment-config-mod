package net.fagan.enchantmentconfig.config;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

/**
 * Settings that are valid but likely to break survival progression. Purely advisory: nothing is
 * blocked. Shared by the server (command replies) and the client (config GUI), so messages use
 * translation keys with an English fallback for players without the mod.
 */
public final class BalanceWarnings {
	/** Option key of {@code no_conflicts}, as the GUI names it. */
	public static final String NO_CONFLICTS = "global.no_conflicts";

	private static final List<Identifier> PROTECTIONS = List.of(id("protection"), id("fire_protection"),
			id("blast_protection"), id("projectile_protection"));
	private static final Identifier PROTECTION = id("protection");
	private static final Identifier MENDING = id("mending");
	private static final Identifier INFINITY = id("infinity");
	private static final Identifier QUICK_CHARGE = id("quick_charge");
	private static final Identifier LURE = id("lure");
	/** Each level takes 0.25 s off the crossbow's 1.25 s charge time, so level 5 charges instantly. */
	private static final int QUICK_CHARGE_INSTANT = 5;
	/** Each level takes 100 ticks off the 100..600 tick wait, so from level 6 the wait never runs and nothing bites. */
	private static final int LURE_BROKEN = 6;
	/** Protection IV on four pieces already reaches the 80% damage reduction cap against most damage. */
	private static final int PROTECTION_VANILLA_MAX = 4;
	private static final double LOOT_MULTIPLIER_LIMIT = 3.0;
	private static final int MOB_POWER_LIMIT = 50;
	private static final int MAX_LISTED = 5;

	/**
	 * One warning.
	 *
	 * @param id      stable name, used in tests
	 * @param message what is wrong and why it matters
	 * @param targets the options it concerns: {@code section.key} for global settings,
	 *                {@code enchantment:<id>} for an enchantment's settings
	 */
	public record Warning(String id, Component message, List<String> targets) { }

	private BalanceWarnings() { }

	public static String enchantmentTarget(Identifier id) {
		return "enchantment:" + id;
	}

	/** @param defaultMaxLevel the data pack max level of an enchantment, or null if it is not loaded */
	public static List<Warning> check(ConfigData config, Function<Identifier, @Nullable Integer> defaultMaxLevel) {
		List<Warning> warnings = new ArrayList<>();
		protectionStacking(config, warnings);

		EnchantmentSettings protection = config.get(PROTECTION);
		if (protection != null && protection.maxLevel() != null && protection.maxLevel() > PROTECTION_VANILLA_MAX) {
			warnings.add(new Warning("protection_level", text("protection_level",
					"Protection above IV reaches the 80%% damage reduction cap with fewer armor pieces.", protection.maxLevel()),
					List.of(enchantmentTarget(PROTECTION))));
		}

		levelInflation(config, defaultMaxLevel, warnings);
		breakpoint(config, QUICK_CHARGE, QUICK_CHARGE_INSTANT, "quick_charge_instant",
				"Quick Charge %s and above loads crossbows instantly, so they fire as fast as you can click.", warnings);
		breakpoint(config, LURE, LURE_BROKEN, "lure_broken",
				"Lure %s and above breaks fishing: the wait for a bite never starts, so nothing is ever caught.", warnings);

		if (config.noConflicts() || removesConflict(config, MENDING, INFINITY) || removesConflict(config, INFINITY, MENDING)) {
			warnings.add(new Warning("mending_infinity", text("mending_infinity",
					"Mending and Infinity can be combined: a bow never breaks and never needs arrows."),
					List.of(NO_CONFLICTS, enchantmentTarget(MENDING), enchantmentTarget(INFINITY))));
		}

		AnvilSettings anvil = config.anvil();
		if (!anvil.tooExpensiveEnabled() && anvil.priorWorkPenaltyMultiplier() == 0.0) {
			warnings.add(new Warning("anvil_unlimited", text("anvil_unlimited",
					"With no \"Too Expensive!\" limit and no prior work penalty, items can be repaired and upgraded forever at a flat cost."),
					List.of("anvil.too_expensive_enabled", "anvil.prior_work_penalty_multiplier")));
		}

		EnchantingTableSettings table = config.enchantingTable();
		int top = EnchantingTableSettings.SLOTS - 1;
		if (table.lapisCost(top) == 0 && table.levelCost(top) == 0) {
			warnings.add(new Warning("free_table", text("free_table",
					"The best enchanting table slot costs no lapis and no levels, so top-tier enchantments are free."),
					List.of("enchanting_table.lapis_cost_3", "enchanting_table.level_cost_3")));
		}

		for (LootCategory category : LootCategory.values()) {
			double multiplier = config.loot().get(category).levelMultiplier();
			if (multiplier > LOOT_MULTIPLIER_LIMIT) {
				warnings.add(new Warning("loot_levels." + category.id(), text("loot_levels",
						"%s loot rolls at %sx level, which hands out end-game gear early.", category.id(), multiplier),
						List.of("loot." + category.id() + ".level_multiplier")));
			}
		}

		if (config.mobEquipment().maxPower() > MOB_POWER_LIMIT) {
			warnings.add(new Warning("mob_power", text("mob_power",
					"Mob gear can roll at power %s, far above a level 30 table: mobs become very hard and drop strong gear.",
					config.mobEquipment().maxPower()), List.of("mob_equipment.max_power")));
		}
		return warnings;
	}

	private static void protectionStacking(ConfigData config, List<Warning> warnings) {
		List<String> targets = new ArrayList<>();
		for (Identifier a : PROTECTIONS) {
			for (Identifier b : PROTECTIONS) {
				if (!a.equals(b) && removesConflict(config, a, b)) {
					targets.add(enchantmentTarget(a));
					break;
				}
			}
		}
		if (config.noConflicts() || !targets.isEmpty()) {
			targets.addFirst(NO_CONFLICTS);
			warnings.add(new Warning("protection_stacking", text("protection_stacking",
					"Protection types can be combined on one armor piece, which makes players nearly immune to damage."), targets));
		}
	}

	private static void levelInflation(ConfigData config, Function<Identifier, @Nullable Integer> defaultMaxLevel, List<Warning> warnings) {
		List<Identifier> inflated = new ArrayList<>();
		config.enchantments().forEach((id, s) -> {
			Integer original = defaultMaxLevel.apply(id);
			if (original != null && s.maxLevel() != null && s.maxLevel() > 2 * original) {
				inflated.add(id);
			}
		});
		if (!inflated.isEmpty()) {
			String listed = String.join(", ", inflated.stream().limit(MAX_LISTED).map(Identifier::toString).toList())
					+ (inflated.size() > MAX_LISTED ? ", ..." : "");
			warnings.add(new Warning("level_inflation", text("level_inflation",
					"%s enchantment(s) go above twice their normal max level (%s).", inflated.size(), listed),
					inflated.stream().map(BalanceWarnings::enchantmentTarget).toList()));
		}
	}

	/** Warns when an enchantment's max level reaches a level where a vanilla formula stops working as intended. */
	private static void breakpoint(ConfigData config, Identifier id, int level, String key, String fallback, List<Warning> warnings) {
		EnchantmentSettings settings = config.get(id);
		if (settings != null && settings.maxLevel() != null && settings.maxLevel() >= level) {
			warnings.add(new Warning(key, text(key, fallback, level), List.of(enchantmentTarget(id))));
		}
	}

	private static boolean removesConflict(ConfigData config, Identifier owner, Identifier other) {
		EnchantmentSettings settings = config.get(owner);
		return settings != null && settings.conflictsRemove().contains(other);
	}

	private static Component text(String key, String fallback, Object... args) {
		return Component.translatableWithFallback("enchanmentconfig.warning." + key, fallback, args);
	}

	private static Identifier id(String path) {
		return Identifier.withDefaultNamespace(path);
	}
}
