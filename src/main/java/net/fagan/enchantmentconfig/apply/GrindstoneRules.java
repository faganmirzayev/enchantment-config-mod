package net.fagan.enchantmentconfig.apply;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.config.EffectiveConfig;

/**
 * Configurable grindstone behavior: the XP refund and "transfer to book".
 *
 * <p>Transfer: an enchanted item plus a plain book produces an enchanted book carrying the item's
 * non-curse enchantments (curses stay on the item, as with normal grinding). Taking it uses up one
 * book and leaves the item, now disenchanted, in its slot. It grants no XP, because no enchantment
 * was destroyed. Like the anvil rules, this runs on both sides from the synced config.
 */
public final class GrindstoneRules {
	private GrindstoneRules() { }

	/** Scales the XP orb value vanilla would drop; 0 drops nothing. */
	public static int xpRefund(int vanillaAmount) {
		return (int) Math.min(Integer.MAX_VALUE, Math.round(vanillaAmount * EffectiveConfig.get().grindstone().xpRefundMultiplier()));
	}

	/** Whether the input slots may accept a plain book, which is only useful for transferring. */
	public static boolean acceptsBook(ItemStack stack) {
		return EffectiveConfig.get().grindstone().transferToBook() && stack.is(Items.BOOK);
	}

	/** The slots of a valid transfer, or null if the two inputs are not one. */
	public record Transfer(int itemSlot, int bookSlot, ItemStack book) { }

	public static @Nullable Transfer findTransfer(ItemStack slot0, ItemStack slot1) {
		if (!EffectiveConfig.get().grindstone().transferToBook()) {
			return null;
		}
		if (isTransferable(slot0) && slot1.is(Items.BOOK)) {
			return new Transfer(0, 1, transferredBook(slot0));
		}
		if (isTransferable(slot1) && slot0.is(Items.BOOK)) {
			return new Transfer(1, 0, transferredBook(slot1));
		}
		return null;
	}

	/** A single item (not a book) with at least one non-curse enchantment. */
	private static boolean isTransferable(ItemStack stack) {
		if (stack.getCount() != 1 || stack.is(Items.ENCHANTED_BOOK)) {
			return false;
		}
		ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
		return enchantments.keySet().stream().anyMatch(holder -> !holder.is(EnchantmentTags.CURSE));
	}

	private static ItemStack transferredBook(ItemStack item) {
		ItemEnchantments.Mutable stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : item.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()) {
			if (!entry.getKey().is(EnchantmentTags.CURSE)) {
				stored.set(entry.getKey(), entry.getIntValue());
			}
		}
		ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
		book.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
		return book;
	}
}
