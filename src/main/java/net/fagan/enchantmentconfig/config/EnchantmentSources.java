package net.fagan.enchantmentconfig.config;

/**
 * Which random sources may hand out one enchantment. Switching a source off stops new villager
 * trades, loot rolls or mob gear from getting the enchantment; unlike {@code enabled: false} it
 * leaves the enchanting table and items players already have alone.
 */
public record EnchantmentSources(boolean villagerTrades, boolean loot, boolean mobEquipment) {
	public static final EnchantmentSources ALL = new EnchantmentSources(true, true, true);

	public boolean allows(AcquisitionSource source) {
		return switch (source) {
			case VILLAGER_TRADES -> villagerTrades;
			case LOOT -> loot;
			case MOB_EQUIPMENT -> mobEquipment;
		};
	}

	public EnchantmentSources with(AcquisitionSource source, boolean value) {
		return new EnchantmentSources(
				source == AcquisitionSource.VILLAGER_TRADES ? value : villagerTrades,
				source == AcquisitionSource.LOOT ? value : loot,
				source == AcquisitionSource.MOB_EQUIPMENT ? value : mobEquipment);
	}
}
