package net.fagan.enchantmentconfig.config;

/**
 * Prices of villager trades that sell an enchanted book, from any profession or mod. {@link #VANILLA}
 * reproduces vanilla behavior exactly: the price vanilla rolls (already doubled for treasure
 * enchantments) is multiplied, rounded and clamped to {@code [bookMinPrice, bookMaxPrice]}.
 *
 * @param bookPriceMultiplier scales the emerald price
 * @param bookMinPrice        the lowest price in emeralds
 * @param bookMaxPrice        the highest price; at most 64 because a trade's price must fit in one stack
 */
public record TradeSettings(double bookPriceMultiplier, int bookMinPrice, int bookMaxPrice) {
	public static final int MIN_PRICE = 1;
	public static final int MAX_PRICE = 64;
	public static final TradeSettings VANILLA = new TradeSettings(1.0, MIN_PRICE, MAX_PRICE);

	public TradeSettings {
		AnvilSettings.checkMultiplier("book_price_multiplier", bookPriceMultiplier);
		if (bookMinPrice < MIN_PRICE || bookMaxPrice > MAX_PRICE || bookMinPrice > bookMaxPrice) {
			throw new IllegalArgumentException("book prices " + bookMinPrice + ".." + bookMaxPrice
					+ " must satisfy " + MIN_PRICE + " <= book_min_price <= book_max_price <= " + MAX_PRICE);
		}
	}

	public TradeSettings withBookPriceMultiplier(double value) {
		return new TradeSettings(value, bookMinPrice, bookMaxPrice);
	}

	public TradeSettings withBookMinPrice(int value) {
		return new TradeSettings(bookPriceMultiplier, value, bookMaxPrice);
	}

	public TradeSettings withBookMaxPrice(int value) {
		return new TradeSettings(bookPriceMultiplier, bookMinPrice, value);
	}
}
