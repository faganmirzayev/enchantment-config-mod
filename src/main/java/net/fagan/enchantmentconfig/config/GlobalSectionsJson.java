package net.fagan.enchantmentconfig.config;

import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import net.fagan.enchantmentconfig.EnchantmentConfig;

/**
 * JSON form of the global {@code anvil} and {@code grindstone} sections. Same leniency as
 * {@link ConfigLoader}: a missing section or value means vanilla, and a bad value is logged and then
 * clamped or replaced by the vanilla default without affecting the rest of the file.
 */
final class GlobalSectionsJson {
	static final String ANVIL = "anvil";
	static final String GRINDSTONE = "grindstone";

	private static final Logger LOGGER = EnchantmentConfig.LOGGER;
	private static final Set<String> ANVIL_FIELDS = Set.of("too_expensive_enabled", "too_expensive_cap",
			"prior_work_penalty_multiplier", "book_cost_multiplier", "item_cost_multiplier", "same_level_upgrade");
	private static final Set<String> GRINDSTONE_FIELDS = Set.of("xp_refund_multiplier", "transfer_to_book");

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
