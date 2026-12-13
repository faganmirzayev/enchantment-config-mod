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
public record ConfigData(
		boolean noConflicts,
		AnvilSettings anvil,
		GrindstoneSettings grindstone,
		EnchantingTableSettings enchantingTable,
		ExistingItemPolicy existingItems,
		EnchantabilitySettings enchantability,
		TradeSettings villagerTrades,
		LootSettings loot,
		MobEquipmentSettings mobEquipment,
		Map<Identifier, EnchantmentSettings> enchantments
) {
	/** Vanilla behavior everywhere. */
	public static final ConfigData EMPTY = new ConfigData(false, AnvilSettings.VANILLA, GrindstoneSettings.VANILLA,
			EnchantingTableSettings.VANILLA, ExistingItemPolicy.VANILLA, EnchantabilitySettings.VANILLA,
			TradeSettings.VANILLA, LootSettings.VANILLA, MobEquipmentSettings.VANILLA, Map.of());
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
		return new ConfigData(value, anvil, grindstone, enchantingTable, existingItems, enchantability, villagerTrades, loot, mobEquipment, enchantments);
	}

	public ConfigData withAnvil(AnvilSettings value) {
		return new ConfigData(noConflicts, value, grindstone, enchantingTable, existingItems, enchantability, villagerTrades, loot, mobEquipment, enchantments);
	}

	public ConfigData withGrindstone(GrindstoneSettings value) {
		return new ConfigData(noConflicts, anvil, value, enchantingTable, existingItems, enchantability, villagerTrades, loot, mobEquipment, enchantments);
	}

	public ConfigData withEnchantingTable(EnchantingTableSettings value) {
		return new ConfigData(noConflicts, anvil, grindstone, value, existingItems, enchantability, villagerTrades, loot, mobEquipment, enchantments);
	}

	public ConfigData withExistingItems(ExistingItemPolicy value) {
		return new ConfigData(noConflicts, anvil, grindstone, enchantingTable, value, enchantability, villagerTrades, loot, mobEquipment, enchantments);
	}

	public ConfigData withEnchantability(EnchantabilitySettings value) {
		return new ConfigData(noConflicts, anvil, grindstone, enchantingTable, existingItems, value, villagerTrades, loot, mobEquipment, enchantments);
	}

	public ConfigData withVillagerTrades(TradeSettings value) {
		return new ConfigData(noConflicts, anvil, grindstone, enchantingTable, existingItems, enchantability, value, loot, mobEquipment, enchantments);
	}

	public ConfigData withLoot(LootSettings value) {
		return new ConfigData(noConflicts, anvil, grindstone, enchantingTable, existingItems, enchantability, villagerTrades, value, mobEquipment, enchantments);
	}

	public ConfigData withMobEquipment(MobEquipmentSettings value) {
		return new ConfigData(noConflicts, anvil, grindstone, enchantingTable, existingItems, enchantability, villagerTrades, loot, value, enchantments);
	}

	public ConfigData withEnchantments(Map<Identifier, EnchantmentSettings> value) {
		return new ConfigData(noConflicts, anvil, grindstone, enchantingTable, existingItems, enchantability, villagerTrades, loot, mobEquipment, value);
	}

	public ConfigData with(Identifier id, EnchantmentSettings settings) {
		Map<Identifier, EnchantmentSettings> copy = new LinkedHashMap<>(enchantments);
		copy.put(id, settings);
		return withEnchantments(copy);
	}

	/**
	 * Drops entries that only repeat the data pack defaults (or say nothing at all), so a shared
	 * config carries only real changes. Entries for enchantments without known defaults are kept.
	 */
	public ConfigData withoutDefaultEntries(Map<Identifier, EnchantmentSettings> defaults) {
		Map<Identifier, EnchantmentSettings> kept = new LinkedHashMap<>(enchantments);
		kept.entrySet().removeIf(e -> e.getValue().equals(EnchantmentSettings.of(null, null)) || e.getValue().equals(defaults.get(e.getKey())));
		return withEnchantments(kept);
	}

	/** Adds the defaults for every enchantment that has no entry, as the generated file does. */
	public ConfigData withDefaultEntries(Map<Identifier, EnchantmentSettings> defaults) {
		Map<Identifier, EnchantmentSettings> filled = new LinkedHashMap<>(enchantments);
		defaults.forEach((id, settings) -> {
			if (filled.size() < MAX_ENCHANTMENTS) {
				filled.putIfAbsent(id, settings);
			}
		});
		return withEnchantments(filled);
	}

	public Set<Identifier> disabledIds() {
		return enchantments.entrySet().stream()
				.filter(e -> !e.getValue().enabled())
				.map(Map.Entry::getKey)
				.collect(Collectors.toUnmodifiableSet());
	}
}
