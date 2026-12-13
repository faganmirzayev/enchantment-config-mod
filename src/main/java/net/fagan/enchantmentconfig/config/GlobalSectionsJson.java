package net.fagan.enchantmentconfig.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import net.fagan.enchantmentconfig.EnchantmentConfig;

/**
 * JSON form of the global sections ({@code anvil}, {@code grindstone}, {@code enchanting_table},
 * {@code existing_items} and {@code enchantability}). Same leniency as
 * {@link ConfigLoader}: a missing section or value means vanilla, and a bad value is logged and then
 * clamped or replaced by the vanilla default without affecting the rest of the file.
 */
final class GlobalSectionsJson {
	static final String ANVIL = "anvil";
	static final String GRINDSTONE = "grindstone";
	static final String ENCHANTING_TABLE = "enchanting_table";
	static final String EXISTING_ITEMS = "existing_items";
	static final String ENCHANTABILITY = "enchantability";

	private static final Logger LOGGER = EnchantmentConfig.LOGGER;
	private static final Set<String> ANVIL_FIELDS = Set.of("too_expensive_enabled", "too_expensive_cap",
			"prior_work_penalty_multiplier", "book_cost_multiplier", "item_cost_multiplier", "same_level_upgrade");
	private static final Set<String> GRINDSTONE_FIELDS = Set.of("xp_refund_multiplier", "transfer_to_book");
	private static final Set<String> ENCHANTING_TABLE_FIELDS = Set.of("lapis_cost_1", "lapis_cost_2", "lapis_cost_3",
			"level_cost_1", "level_cost_2", "level_cost_3", "bookshelf_multiplier", "bookshelf_cap",
			"min_enchantments", "max_enchantments", "show_all_enchantments");
	private static final Set<String> EXISTING_ITEMS_FIELDS = Set.of("policy");
	private static final Set<String> ENCHANTABILITY_FIELDS = Set.of("materials", "items");

	private GlobalSectionsJson() { }

	static AnvilSettings readAnvil(@Nullable JsonElement element) {
		JsonObject json = section(ANVIL, element, ANVIL_FIELDS);
		AnvilSettings v = AnvilSettings.VANILLA;
		return new AnvilSettings(
				bool(json, "too_expensive_enabled", v.tooExpensiveEnabled()),
				integer(json, "too_expensive_cap", v.tooExpensiveCap(), AnvilSettings.MIN_CAP, AnvilSettings.MAX_CAP),
				multiplier(json, "prior_work_penalty_multiplier", v.priorWorkPenaltyMultiplier()),
				multiplier(json, "book_cost_multiplier", v.bookCostMultiplier()),
				multiplier(json, "item_cost_multiplier", v.itemCostMultiplier()),
				bool(json, "same_level_upgrade", v.sameLevelUpgrade()));
	}

	static GrindstoneSettings readGrindstone(@Nullable JsonElement element) {
		JsonObject json = section(GRINDSTONE, element, GRINDSTONE_FIELDS);
		GrindstoneSettings v = GrindstoneSettings.VANILLA;
		return new GrindstoneSettings(
				multiplier(json, "xp_refund_multiplier", v.xpRefundMultiplier()),
				bool(json, "transfer_to_book", v.transferToBook()));
	}

	static EnchantingTableSettings readEnchantingTable(@Nullable JsonElement element) {
		JsonObject json = section(ENCHANTING_TABLE, element, ENCHANTING_TABLE_FIELDS);
		EnchantingTableSettings v = EnchantingTableSettings.VANILLA;
		List<Integer> lapis = new ArrayList<>();
		List<Integer> levels = new ArrayList<>();
		for (int slot = 0; slot < EnchantingTableSettings.SLOTS; slot++) {
			lapis.add(integer(json, "lapis_cost_" + (slot + 1), v.lapisCost(slot), EnchantingTableSettings.MIN_LAPIS, EnchantingTableSettings.MAX_LAPIS));
			levels.add(integer(json, "level_cost_" + (slot + 1), v.levelCost(slot), EnchantingTableSettings.MIN_LEVELS, EnchantingTableSettings.MAX_LEVELS));
		}
		return new EnchantingTableSettings(lapis, levels,
				multiplier(json, "bookshelf_multiplier", v.bookshelfMultiplier()),
				integer(json, "bookshelf_cap", v.bookshelfCap(), 0, EnchantingTableSettings.MAX_BOOKSHELF_CAP),
				integer(json, "min_enchantments", v.minEnchantments(), EnchantingTableSettings.MIN_ENCHANTMENTS, EnchantingTableSettings.MAX_ENCHANTMENTS),
				integer(json, "max_enchantments", v.maxEnchantments(), 0, EnchantingTableSettings.MAX_ENCHANTMENTS),
				bool(json, "show_all_enchantments", v.showAllEnchantments()));
	}

	static ExistingItemPolicy readExistingItems(@Nullable JsonElement element) {
		JsonObject json = section(EXISTING_ITEMS, element, EXISTING_ITEMS_FIELDS);
		JsonElement policy = json.get("policy");
		if (policy == null) {
			return ExistingItemPolicy.VANILLA;
		}
		ExistingItemPolicy value = policy instanceof JsonPrimitive p && p.isString() ? ExistingItemPolicy.byId(p.getAsString()) : null;
		if (value == null) {
			LOGGER.warn("Config: existing_items.policy must be \"leave\", \"clamp\" or \"strip\", got {}; using {}", policy, ExistingItemPolicy.VANILLA);
			return ExistingItemPolicy.VANILLA;
		}
		return value;
	}

	static EnchantabilitySettings readEnchantability(@Nullable JsonElement element) {
		JsonObject json = section(ENCHANTABILITY, element, ENCHANTABILITY_FIELDS);
		return new EnchantabilitySettings(idValueMap(json, "materials"), idValueMap(json, "items"));
	}

	private static Map<Identifier, Integer> idValueMap(JsonObject json, String key) {
		Map<Identifier, Integer> map = new LinkedHashMap<>();
		JsonElement element = json.get(key);
		if (element == null || element.isJsonNull()) {
			return map;
		}
		if (!element.isJsonObject()) {
			LOGGER.warn("Config: enchantability.{} must be an object of ID -> value; ignoring it", key);
			return map;
		}
		for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
			Identifier id = Identifier.tryParse(entry.getKey().startsWith("#") ? entry.getKey().substring(1) : entry.getKey());
			if (map.size() >= EnchantabilitySettings.MAX_ENTRIES) {
				LOGGER.warn("Config: enchantability.{} has more than {} entries; ignoring the rest", key, EnchantabilitySettings.MAX_ENTRIES);
				break;
			} else if (id == null) {
				LOGGER.warn("Config: enchantability.{}: '{}' is not a valid ID; skipping it", key, entry.getKey());
			} else if (!(entry.getValue() instanceof JsonPrimitive p) || !p.isNumber() || p.getAsDouble() != Math.rint(p.getAsDouble())) {
				LOGGER.warn("Config: enchantability.{}.{} must be a whole number, got {}; skipping it", key, id, entry.getValue());
			} else {
				map.put(id, (int) clamp("enchantability." + key + "." + id, p.getAsDouble(), EnchantabilitySettings.MIN_VALUE, EnchantabilitySettings.MAX_VALUE));
			}
		}
		return map;
	}

	static JsonObject write(EnchantingTableSettings table) {
		JsonObject json = new JsonObject();
		for (int slot = 0; slot < EnchantingTableSettings.SLOTS; slot++) {
			json.addProperty("lapis_cost_" + (slot + 1), table.lapisCost(slot));
		}
		for (int slot = 0; slot < EnchantingTableSettings.SLOTS; slot++) {
			json.addProperty("level_cost_" + (slot + 1), table.levelCost(slot));
		}
		json.addProperty("bookshelf_multiplier", table.bookshelfMultiplier());
		json.addProperty("bookshelf_cap", table.bookshelfCap());
		json.addProperty("min_enchantments", table.minEnchantments());
		json.addProperty("max_enchantments", table.maxEnchantments());
		json.addProperty("show_all_enchantments", table.showAllEnchantments());
		return json;
	}

	static JsonObject write(ExistingItemPolicy policy) {
		JsonObject json = new JsonObject();
		json.addProperty("policy", policy.id());
		return json;
	}

	static JsonObject write(EnchantabilitySettings enchantability) {
		JsonObject json = new JsonObject();
		JsonObject materials = new JsonObject();
		enchantability.materials().forEach((id, value) -> materials.addProperty(id.toString(), value));
		JsonObject items = new JsonObject();
		enchantability.items().forEach((id, value) -> items.addProperty(id.toString(), value));
		json.add("materials", materials);
		json.add("items", items);
		return json;
	}

	static JsonObject write(AnvilSettings anvil) {
		JsonObject json = new JsonObject();
		json.addProperty("too_expensive_enabled", anvil.tooExpensiveEnabled());
		json.addProperty("too_expensive_cap", anvil.tooExpensiveCap());
		json.addProperty("prior_work_penalty_multiplier", anvil.priorWorkPenaltyMultiplier());
		json.addProperty("book_cost_multiplier", anvil.bookCostMultiplier());
		json.addProperty("item_cost_multiplier", anvil.itemCostMultiplier());
		json.addProperty("same_level_upgrade", anvil.sameLevelUpgrade());
		return json;
	}

	static JsonObject write(GrindstoneSettings grindstone) {
		JsonObject json = new JsonObject();
		json.addProperty("xp_refund_multiplier", grindstone.xpRefundMultiplier());
		json.addProperty("transfer_to_book", grindstone.transferToBook());
		return json;
	}

	private static JsonObject section(String name, @Nullable JsonElement element, Set<String> known) {
		if (element == null || element.isJsonNull()) {
			return new JsonObject();
		}
		if (!element.isJsonObject()) {
			LOGGER.warn("Config: '{}' must be an object; using vanilla {} rules", name, name);
			return new JsonObject();
		}
		for (String key : element.getAsJsonObject().keySet()) {
			if (!known.contains(key)) {
				LOGGER.warn("Config: unknown setting '{}.{}'; ignoring it", name, key);
			}
		}
		return element.getAsJsonObject();
	}

	private static boolean bool(JsonObject json, String key, boolean fallback) {
		JsonElement element = json.get(key);
		if (element == null) {
			return fallback;
		}
		if (element instanceof JsonPrimitive p && p.isBoolean()) {
			return p.getAsBoolean();
		}
		LOGGER.warn("Config: {} must be true or false, got {}; using {}", key, element, fallback);
		return fallback;
	}

	private static int integer(JsonObject json, String key, int fallback, int min, int max) {
		JsonElement element = json.get(key);
		if (element == null) {
			return fallback;
		}
		if (!(element instanceof JsonPrimitive p) || !p.isNumber() || p.getAsDouble() != Math.rint(p.getAsDouble())) {
			LOGGER.warn("Config: {} must be a whole number, got {}; using {}", key, element, fallback);
			return fallback;
		}
		return (int) clamp(key, p.getAsDouble(), min, max);
	}

	private static double multiplier(JsonObject json, String key, double fallback) {
		JsonElement element = json.get(key);
		if (element == null) {
			return fallback;
		}
		if (!(element instanceof JsonPrimitive p) || !p.isNumber() || !Double.isFinite(p.getAsDouble())) {
			LOGGER.warn("Config: {} must be a number, got {}; using {}", key, element, fallback);
			return fallback;
		}
		return clamp(key, p.getAsDouble(), AnvilSettings.MIN_MULTIPLIER, AnvilSettings.MAX_MULTIPLIER);
	}

	private static double clamp(String key, double value, double min, double max) {
		double clamped = Math.max(min, Math.min(max, value));
		if (clamped != value) {
			LOGGER.warn("Config: {} = {} is outside {}..{}; clamped to {}", key, value, min, max, clamped);
		}
		return clamped;
	}
}
