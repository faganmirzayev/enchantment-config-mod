package net.fagan.enchantmentconfig.config;

/**
 * Global anvil cost rules. {@link #VANILLA} reproduces vanilla behavior exactly, and is what a client
 * uses when the server does not run the mod.
 *
 * <p>Like {@link EnchantmentSettings}, every instance is valid: whatever builds one must clamp bad
 * input first, so the anvil code never has to defend against nonsense values.
 */
public record AnvilSettings(
		boolean tooExpensiveEnabled,
		int tooExpensiveCap,
		double priorWorkPenaltyMultiplier,
		double bookCostMultiplier,
		double itemCostMultiplier,
		boolean sameLevelUpgrade
) {
	/** Vanilla shows "Too Expensive!" at 40 levels. */
	public static final int VANILLA_CAP = 40;
	/** A cap of 1 would leave no affordable price, because renaming always costs at least 1. */
	public static final int MIN_CAP = 2;
	/** The largest cost a client can display (the menu syncs it as a 16-bit value). */
	public static final int MAX_CAP = Short.MAX_VALUE;
	public static final double MIN_MULTIPLIER = 0.0;
	public static final double MAX_MULTIPLIER = 100.0;

	public static final AnvilSettings VANILLA = new AnvilSettings(true, VANILLA_CAP, 1.0, 1.0, 1.0, true);

	public AnvilSettings {
		if (tooExpensiveCap < MIN_CAP || tooExpensiveCap > MAX_CAP) {
			throw new IllegalArgumentException("too_expensive_cap " + tooExpensiveCap + " is outside " + MIN_CAP + ".." + MAX_CAP);
		}
		checkMultiplier("prior_work_penalty_multiplier", priorWorkPenaltyMultiplier);
		checkMultiplier("book_cost_multiplier", bookCostMultiplier);
		checkMultiplier("item_cost_multiplier", itemCostMultiplier);
	}

	public AnvilSettings withTooExpensiveEnabled(boolean value) {
		return new AnvilSettings(value, tooExpensiveCap, priorWorkPenaltyMultiplier, bookCostMultiplier, itemCostMultiplier, sameLevelUpgrade);
	}

	public AnvilSettings withTooExpensiveCap(int value) {
		return new AnvilSettings(tooExpensiveEnabled, value, priorWorkPenaltyMultiplier, bookCostMultiplier, itemCostMultiplier, sameLevelUpgrade);
	}

	public AnvilSettings withPriorWorkPenaltyMultiplier(double value) {
		return new AnvilSettings(tooExpensiveEnabled, tooExpensiveCap, value, bookCostMultiplier, itemCostMultiplier, sameLevelUpgrade);
	}

	public AnvilSettings withBookCostMultiplier(double value) {
		return new AnvilSettings(tooExpensiveEnabled, tooExpensiveCap, priorWorkPenaltyMultiplier, value, itemCostMultiplier, sameLevelUpgrade);
	}

	public AnvilSettings withItemCostMultiplier(double value) {
		return new AnvilSettings(tooExpensiveEnabled, tooExpensiveCap, priorWorkPenaltyMultiplier, bookCostMultiplier, value, sameLevelUpgrade);
	}

	public AnvilSettings withSameLevelUpgrade(boolean value) {
		return new AnvilSettings(tooExpensiveEnabled, tooExpensiveCap, priorWorkPenaltyMultiplier, bookCostMultiplier, itemCostMultiplier, value);
	}

	static void checkMultiplier(String name, double value) {
		if (!(value >= MIN_MULTIPLIER && value <= MAX_MULTIPLIER)) {
			throw new IllegalArgumentException(name + " " + value + " is outside " + MIN_MULTIPLIER + ".." + MAX_MULTIPLIER);
		}
	}
}
