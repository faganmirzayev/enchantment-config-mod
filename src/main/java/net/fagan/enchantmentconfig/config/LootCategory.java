package net.fagan.enchantmentconfig.config;

import java.util.Locale;

/**
 * Loot table groups with their own enchantment settings, decided by the {@code type} of the loot
 * table being rolled (for nested tables, the outermost one).
 */
public enum LootCategory {
	/** {@code minecraft:chest} tables: structure chests, barrels, trial chamber vaults. */
	CHESTS,
	/** {@code minecraft:fishing}. */
	FISHING,
	/** {@code minecraft:entity}: what mobs drop from their loot table (not the gear they wear). */
	MOB_DROPS,
	/** Every other type, such as piglin bartering, archaeology and gifts. */
	OTHER;

	/** The name used in the file and the command. */
	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	@Override
	public String toString() {
		return id();
	}
}
