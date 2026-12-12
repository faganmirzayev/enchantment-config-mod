package net.fagan.enchantmentconfig.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;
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
	private static final List<Consumer<ConfigData>> LISTENERS = new CopyOnWriteArrayList<>();

	private static volatile ConfigData current = ConfigData.EMPTY;
	/** Why the file must not be overwritten, or null if it may be. */
	private static volatile @Nullable String readOnlyReason;
	private static volatile boolean active;

	private ConfigManager() { }

	public static ConfigData get() {
		return current;
	}

	public static Path path() {
		return PATH;
	}

	/**
	 * Whether a logical server in this JVM owns the snapshot (dedicated server, or the integrated
	 * server in singleplayer). False on a client connected to a remote server.
	 */
	public static boolean isActive() {
		return active;
	}

	/** Whether the file on disk is in a state the mod may overwrite. */
	public static boolean isFileWritable() {
		return readOnlyReason == null;
	}

	/** Why the file is not writable, or null if it is. */
	public static @Nullable String readOnlyReason() {
		return readOnlyReason;
	}

	/** Called with the new snapshot whenever it changes. Listeners may run on any server-side thread. */
	public static void addListener(Consumer<ConfigData> listener) {
		LISTENERS.add(listener);
	}

	/** Re-reads the file. Returns false if the file was malformed and the previous snapshot was kept. */
	public static synchronized boolean reloadFromDisk() {
		active = true;
		switch (ConfigLoader.read(PATH)) {
			case ConfigLoader.Result.Missing missing -> {
				LOGGER.info("No config file at {}; using vanilla behavior (it will be generated once the world has loaded)", PATH);
				readOnlyReason = null;
				setCurrent(ConfigData.EMPTY);
				return true;
			}
			case ConfigLoader.Result.Loaded loaded -> {
				readOnlyReason = null;
				if (loaded.fileVersion() > ConfigMigrator.CURRENT_VERSION) {
					readOnlyReason = "the config file was written by a newer version of the mod (format " + loaded.fileVersion() + ")";
				} else if (loaded.fileVersion() < ConfigMigrator.CURRENT_VERSION) {
					migrateFile(loaded);
				}
				setCurrent(loaded.data());
				return true;
			}
			case ConfigLoader.Result.Malformed malformed -> {
				LOGGER.error("Config file {} is not valid ({}). Keeping the previous settings and not overwriting the file until it is fixed.",
						PATH, malformed.reason());
				readOnlyReason = "the config file is malformed; fix it and run /enchconfig reload first";
				return false;
			}
		}
	}

	/** Backs up the old file once, then rewrites it in the current format. */
	private static void migrateFile(ConfigLoader.Result.Loaded loaded) {
		Path backup = PATH.resolveSibling(PATH.getFileName() + ".v" + loaded.fileVersion() + ".bak");
		try {
			if (!Files.exists(backup)) {
				Files.copy(PATH, backup);
			}
			ConfigLoader.write(PATH, loaded.data());
			LOGGER.info("Migrated config file {} from format {} to {} (backup: {})", PATH, loaded.fileVersion(), ConfigMigrator.CURRENT_VERSION, backup.getFileName());
		} catch (IOException e) {
			LOGGER.error("Could not migrate config file {}; it stays in format {} on disk", PATH, loaded.fileVersion(), e);
		}
	}

	private static void setCurrent(ConfigData data) {
		ConfigData previous = current;
		current = data;
		if (!previous.equals(data)) {
			LISTENERS.forEach(listener -> listener.accept(data));
		}
	}

	/**
	 * Applies a change to the snapshot and saves it.
	 *
	 * @throws IOException if the file is malformed on disk or cannot be written; the snapshot is unchanged
	 */
	public static synchronized ConfigData update(UnaryOperator<ConfigData> change) throws IOException {
		String reason = readOnlyReason;
		if (reason != null) {
			throw new IOException(reason);
		}

		ConfigData updated = change.apply(current);
		ConfigLoader.write(PATH, updated);
		setCurrent(updated);
		return updated;
	}

	/**
	 * Adds an entry for every enchantment that is not in the file yet, using the given data-pack
	 * values, so the generated file documents the vanilla (or modded) defaults. Existing entries,
	 * including ones for enchantments that are not currently loaded, are kept untouched.
	 */
	public static synchronized void addMissing(Map<Identifier, EnchantmentSettings> defaults) {
		if (!isFileWritable()) {
			return;
		}

		ConfigData data = current;
		boolean fileExists = PATH.toFile().exists();
		int added = 0;
		for (Map.Entry<Identifier, EnchantmentSettings> entry : defaults.entrySet()) {
			if (data.get(entry.getKey()) != null) {
				continue;
			}
			if (data.enchantments().size() >= ConfigData.MAX_ENCHANTMENTS) {
				LOGGER.warn("More than {} enchantments are loaded; only the first {} get config entries", ConfigData.MAX_ENCHANTMENTS, ConfigData.MAX_ENCHANTMENTS);
				break;
			}
			data = data.with(entry.getKey(), entry.getValue());
			added++;
		}

		if (added == 0 && fileExists) {
			return;
		}

		try {
			ConfigLoader.write(PATH, data);
			setCurrent(data);
			LOGGER.info("{} config file {} ({} new enchantment entries)", fileExists ? "Updated" : "Generated", PATH, added);
		} catch (IOException e) {
			LOGGER.error("Could not write config file {}", PATH, e);
		}
	}

	/** Forgets all settings; called when the server stops. Listeners are not notified: nobody is connected. */
	public static synchronized void clear() {
		current = ConfigData.EMPTY;
		readOnlyReason = null;
		active = false;
	}
}
