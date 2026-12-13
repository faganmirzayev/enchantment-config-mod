package net.fagan.enchantmentconfig.preset;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.config.AnvilSettings;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.EnchantingTableSettings;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.config.ExistingItemPolicy;
import net.fagan.enchantmentconfig.config.GrindstoneSettings;
import net.fagan.enchantmentconfig.config.LootCategory;
import net.fagan.enchantmentconfig.config.LootSettings;
import net.fagan.enchantmentconfig.config.MobEquipmentSettings;
import net.fagan.enchantmentconfig.config.TradeSettings;

/**
 * The presets that ship with the mod. Each one is a complete config built from the data pack
 * defaults of the loaded enchantments, so applying one replaces everything, like
 * {@code /enchconfig reset all} followed by the preset's changes. Both sides can build them: the
 * server to apply one, the client to preview its balance warnings.
 */
public enum BuiltInPreset {
	/** Vanilla behavior everywhere. */
	VANILLA,
	/** Quality-of-life tweaks that keep progression intact: cheaper repairs, book transfer, cheaper books. */
	BALANCED,
	/** Everything combines, higher levels, richer tables and loot. */
	OVERPOWERED,
	/** No Mending, dearer anvils and books, rarer loot enchantments, better-armed mobs. */
	HARDCORE;

	private static final Identifier MENDING = Identifier.withDefaultNamespace("mending");
	/** How far Overpowered raises max levels; single-level enchantments are left alone. */
	private static final int OVERPOWERED_LEVEL_BONUS = 2;

	/** The name used in commands and the GUI. */
	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static @Nullable BuiltInPreset byId(String id) {
		for (BuiltInPreset preset : values()) {
			if (preset.id().equals(id)) {
				return preset;
			}
		}
		return null;
	}

	public static List<String> ids() {
		return Arrays.stream(values()).map(BuiltInPreset::id).toList();
	}

	/** @param defaults data pack max level and weight of every loaded enchantment */
	public ConfigData build(Map<Identifier, EnchantmentSettings> defaults) {
		ConfigData base = ConfigData.EMPTY.withDefaultEntries(defaults);
		return switch (this) {
			case VANILLA -> base;
			case BALANCED -> base
					.withAnvil(AnvilSettings.VANILLA.withPriorWorkPenaltyMultiplier(0.5).withTooExpensiveCap(50))
					.withGrindstone(GrindstoneSettings.VANILLA.withTransferToBook(true))
					.withVillagerTrades(TradeSettings.VANILLA.withBookPriceMultiplier(0.75));
			case OVERPOWERED -> base
					.withNoConflicts(true)
					.withAnvil(AnvilSettings.VANILLA.withTooExpensiveEnabled(false))
					.withEnchantingTable(EnchantingTableSettings.VANILLA.withMinEnchantments(3).withShowAllEnchantments(true))
					.withLoot(allLoot(LootSettings.Category.VANILLA.withLevelMultiplier(2.0)))
					.withEnchantments(raisedLevels(base.enchantments()));
			case HARDCORE -> withoutMending(base)
					.withAnvil(AnvilSettings.VANILLA.withBookCostMultiplier(1.5).withItemCostMultiplier(1.5)
							.withPriorWorkPenaltyMultiplier(2.0).withTooExpensiveCap(30))
					.withVillagerTrades(TradeSettings.VANILLA.withBookPriceMultiplier(2.0))
					.withLoot(allLoot(LootSettings.Category.VANILLA.withEnchantChance(0.5)))
					.withMobEquipment(new MobEquipmentSettings(0.5, 0.75, true, 5, 30))
					.withExistingItems(ExistingItemPolicy.CLAMP);
		};
	}

	private static LootSettings allLoot(LootSettings.Category category) {
		LootSettings loot = LootSettings.VANILLA;
		for (LootCategory c : LootCategory.values()) {
			loot = loot.with(c, category);
		}
		return loot;
	}

	private static Map<Identifier, EnchantmentSettings> raisedLevels(Map<Identifier, EnchantmentSettings> entries) {
		Map<Identifier, EnchantmentSettings> raised = new LinkedHashMap<>();
		entries.forEach((id, s) -> raised.put(id, s.maxLevel() != null && s.maxLevel() > 1
				? s.withMaxLevel(Math.min(EnchantmentSettings.MAX_LEVEL, s.maxLevel() + OVERPOWERED_LEVEL_BONUS))
				: s));
		return raised;
	}

	private static ConfigData withoutMending(ConfigData base) {
		EnchantmentSettings mending = base.get(MENDING);
		return mending == null ? base : base.with(MENDING, mending.withEnabled(false));
	}
}
