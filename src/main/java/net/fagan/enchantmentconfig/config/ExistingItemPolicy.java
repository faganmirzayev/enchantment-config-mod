package net.fagan.enchantmentconfig.config;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * What happens to items players already carry when they hold enchantments the config no longer
 * allows: a disabled enchantment, or a level above the enchantment's current max level.
 */
public enum ExistingItemPolicy {
	/** Change nothing (vanilla). */
	LEAVE,
	/** Lower levels above the max to the max, and remove disabled enchantments. */
	CLAMP,
	/** Remove every disabled enchantment and every enchantment above its max level. */
	STRIP;

	public static final ExistingItemPolicy VANILLA = LEAVE;

	/** The name used in the file and the command. */
	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static @Nullable ExistingItemPolicy byId(String id) {
		for (ExistingItemPolicy policy : values()) {
			if (policy.id().equals(id)) {
				return policy;
			}
		}
		return null;
	}

	@Override
	public String toString() {
		return id();
	}
}
