package net.fagan.enchantmentconfig.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * One row of the enchantment list: what the search and filters match against. Built from the
 * enchantment registry the server sent, so modded enchantments show up without any special case.
 *
 * @param modName   display name of the mod that owns the namespace, or the namespace itself
 * @param itemTypes the item types the enchantment applies to, found by testing one representative
 *                  item of each type against its data pack {@code supported_items}, so modded
 *                  enchantments with their own tags are sorted too; {@link #OTHER_ITEMS} if none match
 */
public record EnchantmentInfo(Holder.Reference<Enchantment> holder, Identifier id, String name, String modName, List<String> itemTypes) {
	public static final String OTHER_ITEMS = "Other";

	/** Filter label and representative item. Types whose item does not exist are skipped. */
	private static final Map<String, String> ITEM_TYPES = new LinkedHashMap<>();

	static {
		ITEM_TYPES.put("Sword", "diamond_sword");
		ITEM_TYPES.put("Axe", "diamond_axe");
		ITEM_TYPES.put("Pickaxe", "diamond_pickaxe");
		ITEM_TYPES.put("Shovel", "diamond_shovel");
		ITEM_TYPES.put("Hoe", "diamond_hoe");
		ITEM_TYPES.put("Spear", "diamond_spear");
		ITEM_TYPES.put("Mace", "mace");
		ITEM_TYPES.put("Trident", "trident");
		ITEM_TYPES.put("Bow", "bow");
		ITEM_TYPES.put("Crossbow", "crossbow");
		ITEM_TYPES.put("Fishing rod", "fishing_rod");
		ITEM_TYPES.put("Helmet", "diamond_helmet");
		ITEM_TYPES.put("Chestplate", "diamond_chestplate");
		ITEM_TYPES.put("Leggings", "diamond_leggings");
		ITEM_TYPES.put("Boots", "diamond_boots");
		ITEM_TYPES.put("Elytra", "elytra");
		ITEM_TYPES.put("Shears", "shears");
		ITEM_TYPES.put("Shield", "shield");
		ITEM_TYPES.put("Brush", "brush");
	}

	/** Every enchantment the connected server has, sorted by name. */
	public static List<EnchantmentInfo> load(RegistryAccess registries) {
		return registries.lookupOrThrow(Registries.ENCHANTMENT).listElements()
				.map(EnchantmentInfo::of)
				.sorted(Comparator.comparing(EnchantmentInfo::name, String.CASE_INSENSITIVE_ORDER))
				.toList();
	}

	/** Filter choices in a fixed, natural order (not alphabetical). */
	public static List<String> itemTypeChoices(List<EnchantmentInfo> infos) {
		List<String> choices = new ArrayList<>();
		choices.add(EnchantmentFilter.ANY);
		ITEM_TYPES.keySet().stream().filter(type -> infos.stream().anyMatch(i -> i.itemTypes().contains(type))).forEach(choices::add);
		if (infos.stream().anyMatch(i -> i.itemTypes().contains(OTHER_ITEMS))) {
			choices.add(OTHER_ITEMS);
		}
		return choices;
	}

	private static EnchantmentInfo of(Holder.Reference<Enchantment> holder) {
		Identifier id = holder.key().identifier();
		HolderSet<Item> supported = holder.value().definition().supportedItems();
		List<String> types = ITEM_TYPES.entrySet().stream()
				.filter(type -> BuiltInRegistries.ITEM.get(Identifier.withDefaultNamespace(type.getValue())).map(supported::contains).orElse(false))
				.map(Map.Entry::getKey)
				.toList();
		return new EnchantmentInfo(holder, id, holder.value().description().getString(), modName(id.getNamespace()),
				types.isEmpty() ? List.of(OTHER_ITEMS) : types);
	}

	private static String modName(String namespace) {
		return FabricLoader.getInstance().getModContainer(namespace)
				.map(mod -> mod.getMetadata().getName())
				.orElse(namespace);
	}

	/** Text the search box matches: display name, id and mod name. */
	String searchText() {
		return (name + " " + id + " " + modName).toLowerCase(Locale.ROOT);
	}
}
