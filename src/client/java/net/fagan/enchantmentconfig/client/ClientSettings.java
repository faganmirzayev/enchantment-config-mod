package net.fagan.enchantmentconfig.client;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.fabricmc.loader.api.FabricLoader;

import net.fagan.enchantmentconfig.EnchantmentConfig;

/**
 * This player's own display preferences, in {@code config/enchanmentconfig-client.json}. Unlike the
 * server config, these never leave the client and change nothing about the game rules.
 */
public final class ClientSettings {
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve(EnchantmentConfig.MOD_ID + "-client.json");
	private static final String BOOK_DESCRIPTIONS = "book_descriptions";

	private static volatile boolean bookDescriptions = true;

	private ClientSettings() { }

	/** Whether enchanted books show what each enchantment does. */
	public static boolean bookDescriptions() {
		return bookDescriptions;
	}

	public static void setBookDescriptions(boolean value) {
		bookDescriptions = value;
		save();
	}

	static void load() {
		if (!Files.exists(PATH)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(PATH, StandardCharsets.UTF_8)) {
			JsonElement root = JsonParser.parseReader(reader);
			if (root.isJsonObject() && root.getAsJsonObject().get(BOOK_DESCRIPTIONS) instanceof JsonPrimitive p && p.isBoolean()) {
				bookDescriptions = p.getAsBoolean();
			}
		} catch (IOException | JsonParseException e) {
			EnchantmentConfig.LOGGER.warn("Could not read {}; using defaults", PATH, e);
		}
	}

	private static void save() {
		JsonObject root = new JsonObject();
		root.addProperty(BOOK_DESCRIPTIONS, bookDescriptions);
		try {
			Files.createDirectories(PATH.getParent());
			try (Writer writer = Files.newBufferedWriter(PATH, StandardCharsets.UTF_8)) {
				writer.write(root.toString());
			}
		} catch (IOException e) {
			EnchantmentConfig.LOGGER.warn("Could not write {}", PATH, e);
		}
	}
}
