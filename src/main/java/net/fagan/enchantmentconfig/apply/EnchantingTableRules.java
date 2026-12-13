package net.fagan.enchantmentconfig.apply;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandom;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

import net.fagan.enchantmentconfig.config.EffectiveConfig;
import net.fagan.enchantmentconfig.config.EnchantingTableSettings;

/**
 * The enchanting table's configurable parts, as pure functions of {@link EffectiveConfig}.
 *
 * <p>Costs are read on both sides: the client checks them before it sends a button click and its
 * screen shows them, the server checks and charges them. The client reads the copy the server
 * synced, so both agree. Bookshelves and the enchantment count only matter where the roll is made,
 * which is always the server.
 */
public final class EnchantingTableRules {
	private EnchantingTableRules() { }

	private static EnchantingTableSettings settings() {
		return EffectiveConfig.get().enchantingTable();
	}

	/** Lapis lazuli consumed by the slot (0..2). */
	public static int lapisCost(int slot) {
		return isSlot(slot) ? settings().lapisCost(slot) : slot + 1;
	}

	/** Experience levels charged by the slot (0..2). */
	public static int levelCost(int slot) {
		return isSlot(slot) ? settings().levelCost(slot) : slot + 1;
	}

	/**
	 * The level a player needs for a slot: the slot's level requirement (the number on the button),
	 * and at least the levels it charges, as in vanilla. 0 stays 0: the slot is empty.
	 */
	public static int requiredLevel(int slot, int buttonCost) {
		return buttonCost <= 0 ? buttonCost : Math.max(buttonCost, levelCost(slot));
	}

	/** The number of bookshelves the table counts, after the multiplier and before the cap. */
	public static int bookshelves(int counted) {
		return (int) Math.min(Integer.MAX_VALUE, Math.round(counted * settings().bookshelfMultiplier()));
	}

	/** Replaces vanilla's cap of 15 bookshelves. */
	public static int bookshelfCap() {
		return settings().bookshelfCap();
	}

	public static boolean showAllEnchantments() {
		return settings().showAllEnchantments();
	}

	/**
	 * Applies the min/max enchantment count to one table roll. It must stay deterministic for a given
	 * seed: the menu rolls once to pick the clue and again when the button is clicked, and both must
	 * give the same result. It therefore only draws from {@code random}, which the menu has just
	 * seeded for this slot.
	 *
	 * <p>Extra enchantments come from the ones the table can offer this item at {@code buttonCost},
	 * compatible with everything already rolled, picked by weight like vanilla's own extra rolls.
	 * When {@code max_enchantments} is set and lower than the minimum, the maximum wins.
	 */
	public static List<EnchantmentInstance> adjustCount(List<EnchantmentInstance> rolled, RandomSource random,
			HolderGetter.Provider access, ItemStack itemStack, int buttonCost) {
		EnchantingTableSettings table = settings();
		int max = table.maxEnchantments();
		int min = max > 0 ? Math.min(table.minEnchantments(), max) : table.minEnchantments();
		if (rolled.isEmpty() || (rolled.size() >= min && (max == 0 || rolled.size() <= max))) {
			return rolled;
		}

		List<EnchantmentInstance> result = new ArrayList<>(rolled);
		if (max > 0) {
			while (result.size() > max) {
				result.removeLast();
			}
		}

		if (result.size() < min) {
			Optional<HolderSet.Named<Enchantment>> tag = access.lookupOrThrow(Registries.ENCHANTMENT).get(EnchantmentTags.IN_ENCHANTING_TABLE);
			if (tag.isPresent()) {
				List<EnchantmentInstance> candidates = EnchantmentHelper.getAvailableEnchantmentResults(buttonCost, itemStack, tag.get().stream());
				for (EnchantmentInstance chosen : result) {
					candidates.removeIf(c -> c.enchantment().equals(chosen.enchantment()));
					EnchantmentHelper.filterCompatibleEnchantments(candidates, chosen);
				}
				while (result.size() < min && !candidates.isEmpty()) {
					Optional<EnchantmentInstance> pick = WeightedRandom.getRandomItem(random, candidates, EnchantmentInstance::weight);
					if (pick.isEmpty()) {
						break;
					}
					result.add(pick.get());
					candidates.removeIf(c -> c.enchantment().equals(pick.get().enchantment()));
					EnchantmentHelper.filterCompatibleEnchantments(candidates, pick.get());
				}
			}
		}

		return result;
	}

	private static boolean isSlot(int slot) {
		return slot >= 0 && slot < EnchantingTableSettings.SLOTS;
	}
}
