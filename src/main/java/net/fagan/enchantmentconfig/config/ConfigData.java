package net.fagan.enchantmentconfig.config;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

/**
 * Immutable snapshot of the whole config. Snapshots are swapped atomically by {@link ConfigManager},
 * so they can be read safely from the parallel registry-loading threads.
 */
public record ConfigData(boolean noConflicts, Map<Identifier, EnchantmentSettings> enchantments) {
	public static final ConfigData EMPTY = new ConfigData(false, Map.of());
	/** Upper bound on configured enchantments; far above any real modpack, but bounds file and packet size. */
	public static final int MAX_ENCHANTMENTS = 4096;

	public ConfigData {
		if (enchantments.size() > MAX_ENCHANTMENTS) {
			throw new IllegalArgumentException(enchantments.size() + " enchantment entries; the limit is " + MAX_ENCHANTMENTS);
		}

		// Keep a stable, sorted order so the written file is easy to diff and read.
		Map<Identifier, EnchantmentSettings> sorted = new LinkedHashMap<>();
		enchantments.entrySet().stream()
				.sorted(Map.Entry.comparingByKey(Comparator.comparing(Identifier::toString)))
				.forEach(e -> sorted.put(e.getKey(), e.getValue()));
		enchantments = Collections.unmodifiableMap(sorted);
	}

	public @Nullable EnchantmentSettings get(Identifier id) {
		return enchantments.get(id);
	}

	public ConfigData withNoConflicts(boolean value) {
		return new ConfigData(value, enchantments);
	}

	public ConfigData with(Identifier id, EnchantmentSettings settings) {
		Map<Identifier, EnchantmentSettings> copy = new LinkedHashMap<>(enchantments);
		copy.put(id, settings);
		return new ConfigData(noConflicts, copy);
	}

	public Set<Identifier> disabledIds() {
		return enchantments.entrySet().stream()
				.filter(e -> !e.getValue().enabled())
				.map(Map.Entry::getKey)
				.collect(Collectors.toUnmodifiableSet());
	}
}
