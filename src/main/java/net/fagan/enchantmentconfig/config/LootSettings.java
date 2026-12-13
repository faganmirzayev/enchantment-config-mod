package net.fagan.enchantmentconfig.config;

import java.util.EnumMap;
import java.util.Map;

/**
 * Enchanted loot, per {@link LootCategory}. Applies to every loot table that uses the vanilla
 * {@code enchant_randomly} or {@code enchant_with_levels} functions, modded tables included.
 *
 * @param categories one entry for every category
 */
public record LootSettings(Map<LootCategory, Category> categories) {
	/**
	 * @param enchantChance   chance (0..1) that an enchanting function runs at all; when it does not,
	 *                        the item stays unenchanted (a book stays a plain book)
	 * @param levelMultiplier scales the power of {@code enchant_with_levels} and the level that
	 *                        {@code enchant_randomly} rolls; levels never leave the enchantment's own range,
	 *                        and raised power stops at 60, past which most enchantments no longer match
	 */
	public record Category(double enchantChance, double levelMultiplier) {
		public static final Category VANILLA = new Category(1.0, 1.0);

		public Category {
			if (!(enchantChance >= 0.0 && enchantChance <= 1.0)) {
				throw new IllegalArgumentException("enchant_chance " + enchantChance + " is outside 0..1");
			}
			AnvilSettings.checkMultiplier("level_multiplier", levelMultiplier);
		}

		public Category withEnchantChance(double value) {
			return new Category(value, levelMultiplier);
		}

		public Category withLevelMultiplier(double value) {
			return new Category(enchantChance, value);
		}
	}

	public static final LootSettings VANILLA = new LootSettings(Map.of());

	/** Fills missing categories with {@link Category#VANILLA}. */
	public LootSettings {
		EnumMap<LootCategory, Category> filled = new EnumMap<>(LootCategory.class);
		for (LootCategory category : LootCategory.values()) {
			filled.put(category, categories.getOrDefault(category, Category.VANILLA));
		}
		categories = Map.copyOf(filled);
	}

	public Category get(LootCategory category) {
		return categories.get(category);
	}

	public LootSettings with(LootCategory category, Category value) {
		EnumMap<LootCategory, Category> copy = new EnumMap<>(categories);
		copy.put(category, value);
		return new LootSettings(copy);
	}

	@Override
	public String toString() {
		StringBuilder text = new StringBuilder("loot[");
		for (LootCategory category : LootCategory.values()) {
			Category c = get(category);
			text.append(category).append(": chance=").append(c.enchantChance()).append(" levels x").append(c.levelMultiplier());
			text.append(category == LootCategory.OTHER ? "]" : ", ");
		}
		return text.toString();
	}
}
