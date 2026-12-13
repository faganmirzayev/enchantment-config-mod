package net.fagan.enchantmentconfig.config;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

/**
 * Enchantability overrides: how good the enchanting table's rolls are for an item (vanilla: wood 15,
 * iron tools 14, gold tools 22, diamond 10, ...). Higher values give more and stronger enchantments.
 *
 * <p>{@code materials} is keyed by an item tag that items are repaired with (their {@code repairable}
 * component), such as {@code minecraft:iron_tool_materials} or {@code minecraft:repairs_iron_armor},
 * so modded tools and armor are covered by their material too. {@code items} is keyed by item ID and
 * wins over the material. A value of 0 makes the item non-enchantable at the table; a positive value
 * on an item that has no enchantability (a shield, elytra, shears) makes it enchantable.
 */
public record EnchantabilitySettings(Map<Identifier, Integer> materials, Map<Identifier, Integer> items) {
	public static final int MIN_VALUE = 0;
	public static final int MAX_VALUE = 255;
	/** Upper bound on each map, so a broken file or packet cannot grow without limit. */
	public static final int MAX_ENTRIES = 4096;

	public static final EnchantabilitySettings VANILLA = new EnchantabilitySettings(Map.of(), Map.of());

	public EnchantabilitySettings {
		materials = check("materials", materials);
		items = check("items", items);
	}

	public boolean isEmpty() {
		return materials.isEmpty() && items.isEmpty();
	}

	/** The override for an item: its own entry, else its repair material's, else null (unchanged). */
	public @Nullable Integer valueFor(Identifier item, @Nullable Identifier repairTag) {
		Integer value = items.get(item);
		if (value == null && repairTag != null) {
			value = materials.get(repairTag);
		}
		return value;
	}

	/** Sets ({@code value != null}) or removes ({@code null}) one material entry. */
	public EnchantabilitySettings withMaterial(Identifier tag, @Nullable Integer value) {
		return new EnchantabilitySettings(edited(materials, tag, value), items);
	}

	/** Sets ({@code value != null}) or removes ({@code null}) one item entry. */
	public EnchantabilitySettings withItem(Identifier item, @Nullable Integer value) {
		return new EnchantabilitySettings(materials, edited(items, item, value));
	}

	private static Map<Identifier, Integer> edited(Map<Identifier, Integer> map, Identifier key, @Nullable Integer value) {
		Map<Identifier, Integer> copy = new LinkedHashMap<>(map);
		if (value == null) {
			copy.remove(key);
		} else {
			copy.put(key, value);
		}
		return copy;
	}

	private static Map<Identifier, Integer> check(String name, Map<Identifier, Integer> map) {
		if (map.size() > MAX_ENTRIES) {
			throw new IllegalArgumentException("enchantability." + name + " has " + map.size() + " entries; the limit is " + MAX_ENTRIES);
		}
		Map<Identifier, Integer> sorted = new LinkedHashMap<>();
		map.entrySet().stream()
				.sorted(Map.Entry.comparingByKey(Comparator.comparing(Identifier::toString)))
				.forEach(e -> {
					int value = e.getValue();
					if (value < MIN_VALUE || value > MAX_VALUE) {
						throw new IllegalArgumentException("enchantability " + e.getKey() + " = " + value + " is outside " + MIN_VALUE + ".." + MAX_VALUE);
					}
					sorted.put(e.getKey(), value);
				});
		return Collections.unmodifiableMap(sorted);
	}
}
