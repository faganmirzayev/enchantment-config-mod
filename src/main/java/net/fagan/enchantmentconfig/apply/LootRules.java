package net.fagan.enchantmentconfig.apply;

import net.minecraft.core.Holder;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.storage.loot.LootContext;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.LootCategory;
import net.fagan.enchantmentconfig.config.LootSettings;

/**
 * The {@code loot} section, applied inside the vanilla {@code enchant_randomly} and
 * {@code enchant_with_levels} functions, so it covers modded loot tables that use them. Every rule
 * leaves the random sequence untouched while its setting is vanilla.
 */
public final class LootRules {
	private LootRules() { }

	/** Whether this enchanting function should do nothing this time ({@code enchant_chance}). */
	public static boolean skipEnchanting(LootContext context) {
		LootSettings.Category settings = settings(context);
		return settings != null && settings.enchantChance() < 1.0 && context.getRandom().nextDouble() >= settings.enchantChance();
	}

	/** {@code enchant_randomly}: scales the rolled level, staying within the enchantment's own range. */
	public static int scaleLevel(LootContext context, Holder<Enchantment> enchantment, int level) {
		LootSettings.Category settings = settings(context);
		if (settings == null || settings.levelMultiplier() == 1.0) {
			return level;
		}
		Enchantment value = enchantment.value();
		long scaled = Math.round(level * settings.levelMultiplier());
		return (int) Math.clamp(scaled, value.getMinLevel(), Math.max(value.getMinLevel(), value.getMaxLevel()));
	}

	/**
	 * Highest power a multiplier can raise {@code enchant_with_levels} to. Each enchantment level only
	 * matches a window of power (sharpness V: 45..65), so far past vanilla's 30-39 nothing matches and
	 * the item would come out unenchanted; tested: power 300 gave no enchantment at all.
	 */
	public static final int MAX_SCALED_POWER = 60;

	/** {@code enchant_with_levels}: scales the enchanting power (like a table level). */
	public static int scalePower(LootContext context, int power) {
		LootSettings.Category settings = settings(context);
		if (settings == null || settings.levelMultiplier() == 1.0) {
			return power;
		}
		long scaled = Math.round(power * settings.levelMultiplier());
		return (int) Math.min(scaled, Math.max(power, MAX_SCALED_POWER));
	}

	private static LootSettings.@Nullable Category settings(LootContext context) {
		LootCategory category = LootRolls.categoryOf(context);
		return category == null ? null : ConfigManager.get().loot().get(category);
	}
}
