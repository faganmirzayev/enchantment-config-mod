package net.fagan.enchantmentconfig.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import net.fagan.enchantmentconfig.EnchantmentConfig;

/**
 * Reads and writes the JSON config file.
 *
 * <p>Parsing is lenient per value: a bad value is logged, then clamped or ignored, and the rest of
 * the file still loads. Only a file that is not valid JSON at all is rejected as a whole.
 */
final class ConfigLoader {
	private static final Logger LOGGER = EnchantmentConfig.LOGGER;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
	private static final Set<String> KNOWN_FIELDS = Set.of("enabled", "max_level", "weight", "supported_items", "conflicts", "trade_max_level", "sources");

	/** Outcome of reading the file. */
	sealed interface Result {
		record Missing() implements Result { }

		/** {@code fileVersion} is the format version the file was written with, before migration. */
		record Loaded(ConfigData data, int fileVersion) implements Result { }

		record Malformed(String reason) implements Result { }
	}

	private ConfigLoader() { }

	static Result read(Path path) {
		if (!Files.exists(path)) {
			return new Result.Missing();
		}

		JsonElement root;
		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			root = JsonParser.parseReader(reader);
		} catch (IOException | JsonParseException e) {
			return new Result.Malformed(e.getMessage());
		}

		return parse(root, path.toString());
	}

	/** Migrates and parses a config document; {@code origin} names it in log messages. */
	static Result parse(JsonElement root, String origin) {
		if (!root.isJsonObject()) {
			return new Result.Malformed("top level must be a JSON object");
		}

		int version = ConfigMigrator.versionOf(root.getAsJsonObject());
		if (version < 0) {
			return new Result.Malformed("'" + ConfigMigrator.VERSION_FIELD + "' must be a whole number >= 0");
		}

		if (version > ConfigMigrator.CURRENT_VERSION) {
			LOGGER.warn("Config: {} is format version {}, but this mod version only understands up to {}; loading what it can",
					origin, version, ConfigMigrator.CURRENT_VERSION);
		}

		ConfigMigrator.Migrated migrated = ConfigMigrator.migrate(root.getAsJsonObject(), version);
		return new Result.Loaded(parseRoot(migrated.root()), version);
	}

	static void write(Path path, ConfigData data) throws IOException {
		JsonObject root = toJson(data);
		Files.createDirectories(path.getParent());
		Path temp = path.resolveSibling(path.getFileName() + ".tmp");
		try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
			GSON.toJson(root, writer);
		}
		Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	/** The whole config as a JSON document in the current format, with its version field. */
	static JsonObject toJson(ConfigData data) {
		JsonObject root = new JsonObject();
		root.addProperty(ConfigMigrator.VERSION_FIELD, ConfigMigrator.CURRENT_VERSION);
		root.addProperty("no_conflicts", data.noConflicts());
		root.add(GlobalSectionsJson.ANVIL, GlobalSectionsJson.write(data.anvil()));
		root.add(GlobalSectionsJson.GRINDSTONE, GlobalSectionsJson.write(data.grindstone()));
		root.add(GlobalSectionsJson.ENCHANTING_TABLE, GlobalSectionsJson.write(data.enchantingTable()));
		root.add(GlobalSectionsJson.EXISTING_ITEMS, GlobalSectionsJson.write(data.existingItems()));
		root.add(GlobalSectionsJson.ENCHANTABILITY, GlobalSectionsJson.write(data.enchantability()));
		root.add(AcquisitionSectionsJson.VILLAGER_TRADES, AcquisitionSectionsJson.write(data.villagerTrades()));
		root.add(AcquisitionSectionsJson.LOOT, AcquisitionSectionsJson.write(data.loot()));
		root.add(AcquisitionSectionsJson.MOB_EQUIPMENT, AcquisitionSectionsJson.write(data.mobEquipment()));
		JsonObject enchantments = new JsonObject();
		data.enchantments().forEach((id, s) -> enchantments.add(id.toString(), toJson(s)));
		root.add("enchantments", enchantments);
		return root;
	}

	private static ConfigData parseRoot(JsonObject root) {
		boolean noConflicts = false;
		JsonElement noConflictsJson = root.get("no_conflicts");
		if (noConflictsJson != null) {
			Boolean value = asBoolean(noConflictsJson);
			if (value == null) {
				LOGGER.warn("Config: 'no_conflicts' must be true or false, got {}; using false", noConflictsJson);
			} else {
				noConflicts = value;
			}
		}

		Map<Identifier, EnchantmentSettings> enchantments = new LinkedHashMap<>();
		JsonElement enchantmentsJson = root.get("enchantments");
		if (enchantmentsJson != null && !enchantmentsJson.isJsonObject()) {
			LOGGER.warn("Config: 'enchantments' must be an object; ignoring it");
		} else if (enchantmentsJson != null) {
			for (Map.Entry<String, JsonElement> entry : enchantmentsJson.getAsJsonObject().entrySet()) {
				Identifier id = Identifier.tryParse(entry.getKey());
				if (enchantments.size() >= ConfigData.MAX_ENCHANTMENTS) {
					LOGGER.warn("Config: more than {} enchantment entries; ignoring the rest", ConfigData.MAX_ENCHANTMENTS);
					break;
				} else if (id == null) {
					LOGGER.warn("Config: '{}' is not a valid enchantment ID; skipping it", entry.getKey());
				} else if (!entry.getValue().isJsonObject()) {
					LOGGER.warn("Config: settings for {} must be an object; skipping it", id);
				} else {
					enchantments.put(id, parseSettings(id, entry.getValue().getAsJsonObject()));
				}
			}
		}

		return new ConfigData(noConflicts, GlobalSectionsJson.readAnvil(root.get(GlobalSectionsJson.ANVIL)),
				GlobalSectionsJson.readGrindstone(root.get(GlobalSectionsJson.GRINDSTONE)),
				GlobalSectionsJson.readEnchantingTable(root.get(GlobalSectionsJson.ENCHANTING_TABLE)),
				GlobalSectionsJson.readExistingItems(root.get(GlobalSectionsJson.EXISTING_ITEMS)),
				GlobalSectionsJson.readEnchantability(root.get(GlobalSectionsJson.ENCHANTABILITY)),
				AcquisitionSectionsJson.readVillagerTrades(root.get(AcquisitionSectionsJson.VILLAGER_TRADES)),
				AcquisitionSectionsJson.readLoot(root.get(AcquisitionSectionsJson.LOOT)),
				AcquisitionSectionsJson.readMobEquipment(root.get(AcquisitionSectionsJson.MOB_EQUIPMENT)), enchantments);
	}

	private static EnchantmentSettings parseSettings(Identifier id, JsonObject json) {
		for (String key : json.keySet()) {
			if (!KNOWN_FIELDS.contains(key)) {
				LOGGER.warn("Config: unknown setting '{}' for {}; ignoring it", key, id);
			}
		}

		boolean enabled = true;
		if (json.has("enabled")) {
			Boolean value = asBoolean(json.get("enabled"));
			if (value == null) {
				LOGGER.warn("Config: {}.enabled must be true or false, got {}; using true", id, json.get("enabled"));
			} else {
				enabled = value;
			}
		}

		Integer maxLevel = parseBoundedInt(id, json, "max_level", EnchantmentSettings.MIN_LEVEL, EnchantmentSettings.MAX_LEVEL);
		Integer weight = parseBoundedInt(id, json, "weight", EnchantmentSettings.MIN_WEIGHT, EnchantmentSettings.MAX_WEIGHT);
		AddRemove items = parseAddRemove(id, json, "supported_items");
		AddRemove conflicts = parseAddRemove(id, json, "conflicts");
		Integer tradeMaxLevel = parseBoundedInt(id, json, "trade_max_level", EnchantmentSettings.MIN_LEVEL, EnchantmentSettings.MAX_LEVEL);
		EnchantmentSources sources = parseSources(id, json.get("sources"));

		return new EnchantmentSettings(enabled, maxLevel, weight, items.add, items.remove, conflicts.add, conflicts.remove, tradeMaxLevel, sources);
	}

	/** Missing sources mean "allowed"; a bad value is logged and treated as allowed. */
	private static EnchantmentSources parseSources(Identifier id, @Nullable JsonElement element) {
		EnchantmentSources sources = EnchantmentSources.ALL;
		if (element == null || element.isJsonNull()) {
			return sources;
		}
		if (!element.isJsonObject()) {
			LOGGER.warn("Config: {}.sources must be an object of source -> true/false; ignoring it", id);
			return sources;
		}
		for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
			AcquisitionSource source = AcquisitionSource.byId(entry.getKey());
			Boolean value = asBoolean(entry.getValue());
			if (source == null) {
				LOGGER.warn("Config: unknown source '{}' for {}; expected villager_trades, loot or mob_equipment", entry.getKey(), id);
			} else if (value == null) {
				LOGGER.warn("Config: {}.sources.{} must be true or false, got {}; using true", id, source, entry.getValue());
			} else {
				sources = sources.with(source, value);
			}
		}
		return sources;
	}

	/** Returns the value clamped to [min, max], or null if absent, null or not an integer. */
	private static @Nullable Integer parseBoundedInt(Identifier id, JsonObject json, String key, int min, int max) {
		JsonElement element = json.get(key);
		if (element == null || element.isJsonNull()) {
			return null;
		}

		if (!(element instanceof JsonPrimitive primitive) || !primitive.isNumber()
				|| primitive.getAsDouble() != Math.rint(primitive.getAsDouble())) {
			LOGGER.warn("Config: {}.{} must be a whole number, got {}; keeping the data pack value", id, key, element);
			return null;
		}

		double raw = primitive.getAsDouble();
		int clamped = (int) Math.max(min, Math.min(max, raw));
		if (clamped != raw) {
			LOGGER.warn("Config: {}.{} = {} is outside {}..{}; clamped to {}", id, key, element, min, max, clamped);
		}

		return clamped;
	}

	private record AddRemove(List<Identifier> add, List<Identifier> remove) { }

	private static AddRemove parseAddRemove(Identifier id, JsonObject json, String key) {
		JsonElement element = json.get(key);
		if (element == null || element.isJsonNull()) {
			return new AddRemove(List.of(), List.of());
		}

		if (!element.isJsonObject()) {
			LOGGER.warn("Config: {}.{} must be an object with 'add' and 'remove' lists; ignoring it", id, key);
			return new AddRemove(List.of(), List.of());
		}

		JsonObject object = element.getAsJsonObject();
		return new AddRemove(
				parseIdList(id, key + ".add", object.get("add")),
				parseIdList(id, key + ".remove", object.get("remove")));
	}

	private static List<Identifier> parseIdList(Identifier owner, String key, @Nullable JsonElement element) {
		if (element == null || element.isJsonNull()) {
			return List.of();
		}

		if (!element.isJsonArray()) {
			LOGGER.warn("Config: {}.{} must be a list of IDs; ignoring it", owner, key);
			return List.of();
		}

		List<Identifier> ids = new ArrayList<>();
		for (JsonElement entry : element.getAsJsonArray()) {
			if (ids.size() >= EnchantmentSettings.MAX_LIST_SIZE) {
				LOGGER.warn("Config: {}.{} has more than {} entries; ignoring the rest", owner, key, EnchantmentSettings.MAX_LIST_SIZE);
				break;
			}

			Identifier id = entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString() ? Identifier.tryParse(entry.getAsString()) : null;
			if (id == null) {
				LOGGER.warn("Config: {}.{} contains invalid ID {}; skipping it", owner, key, entry);
			} else if (!ids.contains(id)) {
				ids.add(id);
			}
		}

		return ids;
	}

	private static @Nullable Boolean asBoolean(JsonElement element) {
		return element instanceof JsonPrimitive p && p.isBoolean() ? p.getAsBoolean() : null;
	}

	private static JsonObject toJson(EnchantmentSettings s) {
		JsonObject json = new JsonObject();
		json.addProperty("enabled", s.enabled());
		json.add("max_level", s.maxLevel() == null ? JsonNull.INSTANCE : new JsonPrimitive(s.maxLevel()));
		json.add("weight", s.weight() == null ? JsonNull.INSTANCE : new JsonPrimitive(s.weight()));
		json.add("supported_items", addRemoveJson(s.supportedItemsAdd(), s.supportedItemsRemove()));
		json.add("conflicts", addRemoveJson(s.conflictsAdd(), s.conflictsRemove()));
		json.add("trade_max_level", s.tradeMaxLevel() == null ? JsonNull.INSTANCE : new JsonPrimitive(s.tradeMaxLevel()));
		JsonObject sources = new JsonObject();
		for (AcquisitionSource source : AcquisitionSource.values()) {
			sources.addProperty(source.id(), s.sources().allows(source));
		}
		json.add("sources", sources);
		return json;
	}

	private static JsonObject addRemoveJson(List<Identifier> add, List<Identifier> remove) {
		JsonObject json = new JsonObject();
		json.add("add", idArray(add));
		json.add("remove", idArray(remove));
		return json;
	}

	private static JsonArray idArray(List<Identifier> ids) {
		JsonArray array = new JsonArray();
		ids.forEach(id -> array.add(id.toString()));
		return array;
	}
}
