package net.fagan.enchantmentconfig.apply;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.config.TradeSettings;

/**
 * Villager trades: the {@code villager_trades} price rules for enchanted books and the
 * per-enchantment {@code trade_max_level}. Applied while a trade is generated from the data-driven
 * {@code villager_trade} entries (26.4), so modded trades are covered and changes reach every trade
 * rolled from then on; trades a villager already has keep their price and level.
 */
public final class TradeRules {
	private TradeRules() { }

	/** The highest level a villager may sell the enchantment at; never below its min level. */
	public static int maxLevel(Holder<Enchantment> enchantment) {
		Enchantment value = enchantment.value();
		int max = value.getMaxLevel();
		EnchantmentSettings settings = enchantment.unwrapKey().map(key -> ConfigManager.get().get(key.identifier())).orElse(null);
		if (settings != null && settings.tradeMaxLevel() != null) {
			max = Math.min(max, settings.tradeMaxLevel());
		}
		return Math.max(value.getMinLevel(), max);
	}

	/** Lowers every enchantment on the item to its trade max level. */
	public static void capLevels(ItemStack stack) {
		ItemEnchantments current = EnchantmentHelper.getEnchantmentsForCrafting(stack);
		if (current.isEmpty()) {
			return;
		}
		EnchantmentHelper.updateEnchantments(stack, mutable -> {
			for (Holder<Enchantment> enchantment : current.keySet()) {
				int cap = maxLevel(enchantment);
				if (current.getLevel(enchantment) > cap) {
					mutable.set(enchantment, cap);
				}
			}
		});
	}

	/**
	 * Lowers the enchantments of trades a villager already has to their trade max level, so a cap set
	 * after the trade was rolled still applies. Prices stay: vanilla does not keep the random part of
	 * the original price, so it cannot be recalculated. Returns the number of offers changed.
	 */
	public static int capOffers(MerchantOffers offers) {
		if (ConfigManager.get().enchantments().values().stream().noneMatch(s -> s.tradeMaxLevel() != null)) {
			return 0;
		}
		int changed = 0;
		for (MerchantOffer offer : offers) {
			ItemStack result = offer.getResult();
			ItemEnchantments before = EnchantmentHelper.getEnchantmentsForCrafting(result);
			capLevels(result);
			if (!before.equals(EnchantmentHelper.getEnchantmentsForCrafting(result))) {
				changed++;
			}
		}
		return changed;
	}

	/** Applies the book price rules to the trade's main cost, if it sells an enchanted book. */
	public static ItemCost bookPrice(ItemCost cost, ItemStack result) {
		TradeSettings settings = ConfigManager.get().villagerTrades();
		ItemEnchantments stored = result.get(DataComponents.STORED_ENCHANTMENTS);
		if (settings.equals(TradeSettings.VANILLA) || stored == null || stored.isEmpty() || cost.count() < 1) {
			return cost;
		}
		long scaled = Math.round(cost.count() * settings.bookPriceMultiplier());
		// The price must fit in one stack of whatever the trade asks for (vanilla clamps the same way).
		int upper = Math.min(settings.bookMaxPrice(), cost.item().value().getDefaultMaxStackSize());
		int price = (int) Math.clamp(scaled, Math.min(settings.bookMinPrice(), upper), upper);
		return new ItemCost(cost.item(), price, cost.components());
	}
}
