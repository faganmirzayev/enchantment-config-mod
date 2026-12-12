package net.fagan.enchantmentconfig.apply;

import net.fagan.enchantmentconfig.config.AnvilSettings;
import net.fagan.enchantmentconfig.config.EffectiveConfig;

/**
 * The anvil cost formula's configurable parts, as pure functions of {@link EffectiveConfig}.
 *
 * <p>Both the server and the client call these from {@code AnvilMenu.createResult} and the client's
 * anvil screen. The client reads the copy the server synced, so it computes exactly the cost the
 * server charges. That matters because the server only re-sends the cost when its own value
 * changes, so a client that worked out a different number would keep showing it.
 */
public final class AnvilRules {
	/**
	 * Stand-in for "no cap". The menu syncs the cost to clients as a 16-bit value (verified in
	 * {@code ClientboundContainerSetDataPacket}), so no client can display a cost above this; refusing
	 * such costs keeps "the number shown" equal to "the number charged". Vanilla also prices a stack
	 * of items at the cap to block it, so the value must stay a real, affordable-looking price.
	 */
	public static final int DISABLED_CAP = Short.MAX_VALUE;

	private AnvilRules() { }

	private static AnvilSettings settings() {
		return EffectiveConfig.get().anvil();
	}

	/** Replaces vanilla's hard-coded 40: costs at or above this are "Too Expensive!" in survival. */
	public static int tooExpensiveCap() {
		AnvilSettings anvil = settings();
		return anvil.tooExpensiveEnabled() ? anvil.tooExpensiveCap() : DISABLED_CAP;
	}

	/** Replaces vanilla's 39: the most a rename-only operation may cost, so renaming always stays possible. */
	public static int renameOnlyMaxCost() {
		return tooExpensiveCap() - 1;
	}

	/** Scales the prior-work penalty (the sum of both inputs' {@code repair_cost}); 0 disables it. */
	public static long priorWorkPenalty(long vanillaPenalty) {
		return Math.round(vanillaPenalty * settings().priorWorkPenaltyMultiplier());
	}

	/**
	 * Scales the fee for one applied enchantment ({@code fee * level}). Vanilla already halves the
	 * fee for books; the multiplier applies on top of that. A fee never drops below 1, because a
	 * total price of 0 tells vanilla there is nothing to do and the result would vanish.
	 */
	public static int enchantmentFee(int vanillaFee, boolean fromBook) {
		if (vanillaFee <= 0) {
			return vanillaFee;
		}
		double multiplier = fromBook ? settings().bookCostMultiplier() : settings().itemCostMultiplier();
		return (int) Math.clamp(Math.round(vanillaFee * multiplier), 1, DISABLED_CAP);
	}

	/** Whether two equal levels combine into the next level (vanilla) or just stay at that level. */
	public static boolean sameLevelUpgrades() {
		return settings().sameLevelUpgrade();
	}
}
