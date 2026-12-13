package net.fagan.enchantmentconfig.config;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import net.fagan.enchantmentconfig.EnchantmentConfig;

/**
 * JSON form of the {@code villager_trades}, {@code loot} and {@code mob_equipment} sections, with the
 * same leniency as {@link GlobalSectionsJson}: missing means vanilla, and a bad value is logged and
 * then clamped or replaced without affecting the rest of the file.
 */
final class AcquisitionSectionsJson {
	static final String VILLAGER_TRADES = "villager_trades";
	static final String LOOT = "loot";
	static final String MOB_EQUIPMENT = "mob_equipment";

	private static final Logger LOGGER = EnchantmentConfig.LOGGER;
	private static final Set<String> TRADE_FIELDS = Set.of("book_price_multiplier", "book_min_price", "book_max_price");
	private static final Set<String> LOOT_CATEGORY_FIELDS = Set.of("enchant_chance", "level_multiplier");
	private static final Set<String> MOB_FIELDS = Set.of("weapon_chance", "armor_chance", "scale_with_difficulty", "min_power", "max_power");

	private AcquisitionSectionsJson() { }

	static TradeSettings readVillagerTrades(@Nullable JsonElement element) {
		JsonObject json = GlobalSectionsJson.section(VILLAGER_TRADES, element, TRADE_FIELDS);
		TradeSettings v = TradeSettings.VANILLA;
		int min = GlobalSectionsJson.integer(json, "book_min_price", v.bookMinPrice(), TradeSettings.MIN_PRICE, TradeSettings.MAX_PRICE);
		int max = GlobalSectionsJson.integer(json, "book_max_price", v.bookMaxPrice(), TradeSettings.MIN_PRICE, TradeSettings.MAX_PRICE);
		if (min > max) {
			LOGGER.warn("Config: villager_trades.book_min_price {} is above book_max_price {}; using {} for both", min, max, min);
			max = min;
		}
		return new TradeSettings(GlobalSectionsJson.multiplier(json, "book_price_multiplier", v.bookPriceMultiplier()), min, max);
	}

	static LootSettings readLoot(@Nullable JsonElement element) {
		Set<String> categories = new HashSet<>();
		for (LootCategory category : LootCategory.values()) {
			categories.add(category.id());
		}
		JsonObject json = GlobalSectionsJson.section(LOOT, element, categories);
		Map<LootCategory, LootSettings.Category> values = new EnumMap<>(LootCategory.class);
		for (LootCategory category : LootCategory.values()) {
			JsonObject c = GlobalSectionsJson.section(LOOT + "." + category.id(), json.get(category.id()), LOOT_CATEGORY_FIELDS);
			LootSettings.Category v = LootSettings.Category.VANILLA;
			values.put(category, new LootSettings.Category(
					chance(c, "enchant_chance", v.enchantChance()),
					GlobalSectionsJson.multiplier(c, "level_multiplier", v.levelMultiplier())));
		}
		return new LootSettings(values);
	}

	static MobEquipmentSettings readMobEquipment(@Nullable JsonElement element) {
		JsonObject json = GlobalSectionsJson.section(MOB_EQUIPMENT, element, MOB_FIELDS);
		MobEquipmentSettings v = MobEquipmentSettings.VANILLA;
		int min = GlobalSectionsJson.integer(json, "min_power", v.minPower(), MobEquipmentSettings.MIN_POWER, MobEquipmentSettings.MAX_POWER);
		int max = GlobalSectionsJson.integer(json, "max_power", v.maxPower(), MobEquipmentSettings.MIN_POWER, MobEquipmentSettings.MAX_POWER);
		if (min > max) {
			LOGGER.warn("Config: mob_equipment.min_power {} is above max_power {}; using {} for both", min, max, min);
			max = min;
		}
		return new MobEquipmentSettings(
				chance(json, "weapon_chance", v.weaponChance()),
				chance(json, "armor_chance", v.armorChance()),
				GlobalSectionsJson.bool(json, "scale_with_difficulty", v.scaleWithDifficulty()),
				min, max);
	}

	static JsonObject write(TradeSettings trades) {
		JsonObject json = new JsonObject();
		json.addProperty("book_price_multiplier", trades.bookPriceMultiplier());
		json.addProperty("book_min_price", trades.bookMinPrice());
		json.addProperty("book_max_price", trades.bookMaxPrice());
		return json;
	}

	static JsonObject write(LootSettings loot) {
		JsonObject json = new JsonObject();
		for (LootCategory category : LootCategory.values()) {
			JsonObject c = new JsonObject();
			c.addProperty("enchant_chance", loot.get(category).enchantChance());
			c.addProperty("level_multiplier", loot.get(category).levelMultiplier());
			json.add(category.id(), c);
		}
		return json;
	}

	static JsonObject write(MobEquipmentSettings mobs) {
		JsonObject json = new JsonObject();
		json.addProperty("weapon_chance", mobs.weaponChance());
		json.addProperty("armor_chance", mobs.armorChance());
		json.addProperty("scale_with_difficulty", mobs.scaleWithDifficulty());
		json.addProperty("min_power", mobs.minPower());
		json.addProperty("max_power", mobs.maxPower());
		return json;
	}

	private static double chance(JsonObject json, String key, double fallback) {
		JsonElement element = json.get(key);
		if (element == null) {
			return fallback;
		}
		if (!(element instanceof JsonPrimitive p) || !p.isNumber() || !Double.isFinite(p.getAsDouble())) {
			LOGGER.warn("Config: {} must be a number from 0 to 1, got {}; using {}", key, element, fallback);
			return fallback;
		}
		return GlobalSectionsJson.clamp(key, p.getAsDouble(), 0.0, 1.0);
	}
}
