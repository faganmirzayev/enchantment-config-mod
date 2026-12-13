package net.fagan.enchantmentconfig.config;

import java.util.List;

/**
 * Global enchanting table rules. {@link #VANILLA} reproduces vanilla behavior exactly, and is what a
 * client uses when the server does not run the mod.
 *
 * <p>Slots are indexed 0..2 here (the top, middle and bottom buttons); the file and the command call
 * them 1..3. Like the other settings records, every instance is valid: whatever builds one must
 * clamp bad input first.
 *
 * @param lapisCosts           lapis lazuli consumed by each slot (vanilla 1, 2, 3)
 * @param levelCosts           experience levels charged by each slot (vanilla 1, 2, 3); the player
 *                             must also meet the slot's displayed level requirement, as in vanilla
 * @param bookshelfMultiplier  scales the number of bookshelves the table counts
 * @param bookshelfCap         the most bookshelves that count, after the multiplier (vanilla 15)
 * @param minEnchantments      the fewest enchantments a table roll gives, if enough compatible ones exist (vanilla 1)
 * @param maxEnchantments      the most enchantments a table roll gives; 0 means no limit (vanilla)
 * @param showAllEnchantments  whether players with the mod see every enchantment a slot will give, not just one clue
 */
public record EnchantingTableSettings(
		List<Integer> lapisCosts,
		List<Integer> levelCosts,
		double bookshelfMultiplier,
		int bookshelfCap,
		int minEnchantments,
		int maxEnchantments,
		boolean showAllEnchantments
) {
	public static final int SLOTS = 3;
	/** The lapis slot holds one stack. */
	public static final int MIN_LAPIS = 0;
	public static final int MAX_LAPIS = 64;
	public static final int MIN_LEVELS = 0;
	public static final int MAX_LEVELS = 1000;
	public static final int VANILLA_BOOKSHELF_CAP = 15;
	/**
	 * Keeps every slot's level requirement far below what the menu can sync to clients (a 16-bit
	 * value): the highest slot needs at most about {@code 8 + cap * 2.5} levels.
	 */
	public static final int MAX_BOOKSHELF_CAP = 1000;
	public static final int MIN_ENCHANTMENTS = 1;
	public static final int MAX_ENCHANTMENTS = 64;

	public static final EnchantingTableSettings VANILLA = new EnchantingTableSettings(
			List.of(1, 2, 3), List.of(1, 2, 3), 1.0, VANILLA_BOOKSHELF_CAP, MIN_ENCHANTMENTS, 0, false);

	public EnchantingTableSettings {
		checkSlots("lapis_cost", lapisCosts, MIN_LAPIS, MAX_LAPIS);
		checkSlots("level_cost", levelCosts, MIN_LEVELS, MAX_LEVELS);
		lapisCosts = List.copyOf(lapisCosts);
		levelCosts = List.copyOf(levelCosts);
		AnvilSettings.checkMultiplier("bookshelf_multiplier", bookshelfMultiplier);
		checkRange("bookshelf_cap", bookshelfCap, 0, MAX_BOOKSHELF_CAP);
		checkRange("min_enchantments", minEnchantments, MIN_ENCHANTMENTS, MAX_ENCHANTMENTS);
		checkRange("max_enchantments", maxEnchantments, 0, MAX_ENCHANTMENTS);
	}

	public int lapisCost(int slot) {
		return lapisCosts.get(slot);
	}

	public int levelCost(int slot) {
		return levelCosts.get(slot);
	}

	public EnchantingTableSettings withLapisCost(int slot, int value) {
		return new EnchantingTableSettings(replaced(lapisCosts, slot, value), levelCosts, bookshelfMultiplier, bookshelfCap, minEnchantments, maxEnchantments, showAllEnchantments);
	}

	public EnchantingTableSettings withLevelCost(int slot, int value) {
		return new EnchantingTableSettings(lapisCosts, replaced(levelCosts, slot, value), bookshelfMultiplier, bookshelfCap, minEnchantments, maxEnchantments, showAllEnchantments);
	}

	public EnchantingTableSettings withBookshelfMultiplier(double value) {
		return new EnchantingTableSettings(lapisCosts, levelCosts, value, bookshelfCap, minEnchantments, maxEnchantments, showAllEnchantments);
	}

	public EnchantingTableSettings withBookshelfCap(int value) {
		return new EnchantingTableSettings(lapisCosts, levelCosts, bookshelfMultiplier, value, minEnchantments, maxEnchantments, showAllEnchantments);
	}

	public EnchantingTableSettings withMinEnchantments(int value) {
		return new EnchantingTableSettings(lapisCosts, levelCosts, bookshelfMultiplier, bookshelfCap, value, maxEnchantments, showAllEnchantments);
	}

	public EnchantingTableSettings withMaxEnchantments(int value) {
		return new EnchantingTableSettings(lapisCosts, levelCosts, bookshelfMultiplier, bookshelfCap, minEnchantments, value, showAllEnchantments);
	}

	public EnchantingTableSettings withShowAllEnchantments(boolean value) {
		return new EnchantingTableSettings(lapisCosts, levelCosts, bookshelfMultiplier, bookshelfCap, minEnchantments, maxEnchantments, value);
	}

	private static List<Integer> replaced(List<Integer> list, int slot, int value) {
		Integer[] copy = list.toArray(new Integer[0]);
		copy[slot] = value;
		return List.of(copy);
	}

	private static void checkSlots(String name, List<Integer> values, int min, int max) {
		if (values.size() != SLOTS) {
			throw new IllegalArgumentException(name + " needs exactly " + SLOTS + " values, got " + values.size());
		}
		for (int i = 0; i < SLOTS; i++) {
			checkRange(name + "_" + (i + 1), values.get(i), min, max);
		}
	}

	private static void checkRange(String name, int value, int min, int max) {
		if (value < min || value > max) {
			throw new IllegalArgumentException(name + " " + value + " is outside " + min + ".." + max);
		}
	}
}
