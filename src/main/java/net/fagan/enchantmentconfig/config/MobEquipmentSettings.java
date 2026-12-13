package net.fagan.enchantmentconfig.config;

/**
 * Enchanted gear on spawning mobs (zombies, skeletons, piglins, skeleton horsemen...). {@link #VANILLA}
 * reproduces vanilla behavior exactly.
 *
 * <p>Vanilla rolls each worn item separately: the weapon is enchanted with 25% and each armor piece
 * with 50% times the regional difficulty factor (0 below about Normal, 1 on hard at full moon), and
 * the enchanting power ranges from 5 up to 5 + 17 times that factor.
 *
 * @param weaponChance         chance (0..1) for the main-hand item
 * @param armorChance          chance (0..1) for each armor piece
 * @param scaleWithDifficulty  whether chance and power are scaled by the regional difficulty factor
 * @param minPower             lowest enchanting power, like an enchanting table level
 * @param maxPower             highest enchanting power
 */
public record MobEquipmentSettings(double weaponChance, double armorChance, boolean scaleWithDifficulty, int minPower, int maxPower) {
	public static final int MIN_POWER = 1;
	public static final int MAX_POWER = 1000;
	public static final MobEquipmentSettings VANILLA = new MobEquipmentSettings(0.25, 0.5, true, 5, 22);

	public MobEquipmentSettings {
		checkChance("weapon_chance", weaponChance);
		checkChance("armor_chance", armorChance);
		if (minPower < MIN_POWER || maxPower > MAX_POWER || minPower > maxPower) {
			throw new IllegalArgumentException("power " + minPower + ".." + maxPower
					+ " must satisfy " + MIN_POWER + " <= min_power <= max_power <= " + MAX_POWER);
		}
	}

	/** Whether the power settings are vanilla's, so the data pack's own provider can be used as is. */
	public boolean vanillaPower() {
		return scaleWithDifficulty == VANILLA.scaleWithDifficulty && minPower == VANILLA.minPower && maxPower == VANILLA.maxPower;
	}

	public MobEquipmentSettings withWeaponChance(double value) {
		return new MobEquipmentSettings(value, armorChance, scaleWithDifficulty, minPower, maxPower);
	}

	public MobEquipmentSettings withArmorChance(double value) {
		return new MobEquipmentSettings(weaponChance, value, scaleWithDifficulty, minPower, maxPower);
	}

	public MobEquipmentSettings withScaleWithDifficulty(boolean value) {
		return new MobEquipmentSettings(weaponChance, armorChance, value, minPower, maxPower);
	}

	public MobEquipmentSettings withMinPower(int value) {
		return new MobEquipmentSettings(weaponChance, armorChance, scaleWithDifficulty, value, maxPower);
	}

	public MobEquipmentSettings withMaxPower(int value) {
		return new MobEquipmentSettings(weaponChance, armorChance, scaleWithDifficulty, minPower, value);
	}

	static void checkChance(String name, double value) {
		if (!(value >= 0.0 && value <= 1.0)) {
			throw new IllegalArgumentException(name + " " + value + " is outside 0..1");
		}
	}
}
