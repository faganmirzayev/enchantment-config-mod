package net.fagan.enchantmentconfig.config;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

/** The ways besides the enchanting table that an enchantment can be handed out at random. */
public enum AcquisitionSource {
	VILLAGER_TRADES,
	LOOT,
	MOB_EQUIPMENT;

	/** The name used in the file and the command. */
	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static @Nullable AcquisitionSource byId(String id) {
		for (AcquisitionSource source : values()) {
			if (source.id().equals(id)) {
				return source;
			}
		}
		return null;
	}

	@Override
	public String toString() {
		return id();
	}
}
