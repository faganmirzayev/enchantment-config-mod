package net.fagan.enchantmentconfig.config;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.UnaryOperator;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;

import net.fagan.enchantmentconfig.EnchantmentConfig;

/**
 * Owns the current config snapshot and the config file.
 *
 * <p>The snapshot is only ever filled by server-side code (registry loading, data-pack reload,
 * commands) and is cleared when the server stops, so a client connected to a remote server never
 * applies its own local file. If the file on disk cannot be parsed, the previous snapshot stays
 * active and the file is never overwritten until it has been fixed, so a typo cannot destroy
 * the admin's edits.
 */
public final class ConfigManager {
	private static final Logger LOGGER = EnchantmentConfig.LOGGER;
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve(EnchantmentConfig.MOD_ID + ".json");

	private static volatile ConfigData current = ConfigData.EMPTY;
	private static volatile boolean fileWritable = true;

	private ConfigManager() { }

	public static ConfigData get() {
		return current;
	}

	public static Path path() {
		return PATH;
	}

	/** Whether the file on disk is in a state the mod may overwrite (false while it is malformed). */
	public static boolean isFileWritable() {
		return fileWritable;
	}

	/** Re-reads the file. Returns false if the file was malformed and the previous snapshot was kept. */
	public static synchronized boolean reloadFromDisk() {
		switch (ConfigLoader.read(PATH)) {
			case ConfigLoader.Result.Missing missing -> {
				LOGGER.info("No config file at {}; using vanilla behavior (it will be generated once the world has loaded)", PATH);
				current = ConfigData.EMPTY;
				fileWritable = true;
				return true;
			}
			case ConfigLoader.Result.Loaded loaded -> {
				current = loaded.data();
				fileWritable = true;
				return true;
			}
			case ConfigLoader.Result.Malformed malformed -> {
				LOGGER.error("Config file {} is not valid JSON ({}). Keeping the previous settings and not overwriting the file until it is fixed.",
						PATH, malformed.reason());
				fileWritable = false;
				return false;
			}
		}
	}

	/**
	 * Applies a change to the snapshot and saves it.
	 *
	 * @throws IOException if the file is malformed on disk or cannot be written; the snapshot is unchanged
	 */
	public static synchronized ConfigData update(UnaryOperator<ConfigData> change) throws IOException {
		if (!fileWritable) {
			throw new IOException("the config file is malformed; fix it and run /enchconfig reload first");
		}

		ConfigData updated = change.apply(current);
		ConfigLoader.write(PATH, updated);
		current = updated;
		return updated;
	}

	/**
	 * Adds an entry for every enchantment that is not in the file yet, using the given data-pack
	 * values, so the generated file documents the vanilla (or modded) defaults. Existing entries,
	 * including ones for enchantments that are not currently loaded, are kept untouched.
	 */
	public static synchronized void addMissing(Map<Identifier, EnchantmentSettings> defaults) {
		if (!fileWritable) {
			return;
		}

		ConfigData data = current;
		boolean fileExists = PATH.toFile().exists();
		int added = 0;
		for (Map.Entry<Identifier, EnchantmentSettings> entry : defaults.entrySet()) {
			if (data.get(entry.getKey()) == null) {
				data = data.with(entry.getKey(), entry.getValue());
				added++;
			}
		}

		if (added == 0 && fileExists) {
			return;
		}

		try {
			ConfigLoader.write(PATH, data);
			current = data;
			LOGGER.info("{} config file {} ({} new enchantment entries)", fileExists ? "Updated" : "Generated", PATH, added);
		} catch (IOException e) {
			LOGGER.error("Could not write config file {}", PATH, e);
		}
	}

	/** Forgets all settings; called when the server stops. */
	public static synchronized void clear() {
		current = ConfigData.EMPTY;
		fileWritable = true;
	}
}
