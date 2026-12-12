package net.fagan.enchantmentconfig.apply;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.config.EnchantmentSettings;

/**
 * The values each enchantment had in its data pack before this mod changed it. They are recorded
 * during registry loading and used to generate default config entries and to implement
 * {@code /enchconfig reset}.
 */
public final class DataPackDefaults {
	private static final Map<Identifier, EnchantmentSettings> DEFAULTS = new ConcurrentHashMap<>();

	private DataPackDefaults() { }

	static void clear() {
		DEFAULTS.clear();
	}

	static void record(Identifier id, int maxLevel, int weight) {
		DEFAULTS.put(id, EnchantmentSettings.of(maxLevel, weight));
	}

	public static @Nullable EnchantmentSettings get(Identifier id) {
		return DEFAULTS.get(id);
	}

	public static Map<Identifier, EnchantmentSettings> all() {
		return Map.copyOf(DEFAULTS);
	}
}
