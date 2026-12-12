package net.fagan.enchantmentconfig.config;

/**
 * Global grindstone rules. {@link #VANILLA} reproduces vanilla behavior exactly.
 *
 * @param xpRefundMultiplier scales the experience dropped when enchantments are ground off (0 = none)
 * @param transferToBook     whether an enchanted item plus a plain book moves the enchantments onto the book
 */
public record GrindstoneSettings(double xpRefundMultiplier, boolean transferToBook) {
	public static final GrindstoneSettings VANILLA = new GrindstoneSettings(1.0, false);

	public GrindstoneSettings {
		AnvilSettings.checkMultiplier("xp_refund_multiplier", xpRefundMultiplier);
	}

	public GrindstoneSettings withXpRefundMultiplier(double value) {
		return new GrindstoneSettings(value, transferToBook);
	}

	public GrindstoneSettings withTransferToBook(boolean value) {
		return new GrindstoneSettings(xpRefundMultiplier, value);
	}
}
