package net.fagan.enchantmentconfig.preset;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.config.ConfigCodec;
import net.fagan.enchantmentconfig.config.ConfigData;

/**
 * A folder of named config documents under {@code config/enchanmentconfig/}: user presets and
 * exported configs. Names are restricted to a safe file-name alphabet, so a name can never point
 * outside the folder.
 */
public final class ConfigFolder {
	public static final ConfigFolder PRESETS = in("presets");
	public static final ConfigFolder EXPORTS = in("exports");
	public static final int MAX_NAME_LENGTH = 48;
	private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1," + MAX_NAME_LENGTH + "}");
	private static final String EXTENSION = ".json";

	private final Path dir;

	public ConfigFolder(Path dir) {
		this.dir = dir;
	}

	private static ConfigFolder in(String name) {
		return new ConfigFolder(FabricLoader.getInstance().getConfigDir().resolve(EnchantmentConfig.MOD_ID).resolve(name));
	}

	/** Lower-cases a name; whether it is usable is up to {@link #isValidName}. */
	public static String normalize(String name) {
		return name.strip().toLowerCase(Locale.ROOT);
	}

	public static boolean isValidName(String name) {
		return NAME.matcher(name).matches();
	}

	public Path dir() {
		return dir;
	}

	public Path path(String name) {
		requireValid(name);
		return dir.resolve(name + EXTENSION);
	}

	/** The names of every document in the folder, sorted; empty if the folder does not exist. */
	public List<String> names() {
		if (!Files.isDirectory(dir)) {
			return List.of();
		}
		try (Stream<Path> files = Files.list(dir)) {
			return files.map(path -> path.getFileName().toString())
					.filter(file -> file.endsWith(EXTENSION))
					.map(file -> file.substring(0, file.length() - EXTENSION.length()))
					.filter(ConfigFolder::isValidName)
					.sorted()
					.toList();
		} catch (IOException e) {
			EnchantmentConfig.LOGGER.warn("Could not list {}", dir, e);
			return List.of();
		}
	}

	public boolean exists(String name) {
		return isValidName(name) && Files.isRegularFile(path(name));
	}

	/**
	 * @throws IOException              if the file is missing or unreadable
	 * @throws IllegalArgumentException if the name is invalid or the file is not a valid config
	 */
	public ConfigData load(String name) throws IOException {
		return ConfigCodec.readFile(path(name));
	}

	public void save(String name, ConfigData data) throws IOException {
		ConfigCodec.writeFile(path(name), data);
		EnchantmentConfig.LOGGER.info("Saved {}", path(name));
	}

	/** Returns false if there was no such document. */
	public boolean delete(String name) throws IOException {
		boolean deleted = Files.deleteIfExists(path(name));
		if (deleted) {
			EnchantmentConfig.LOGGER.info("Deleted {}", path(name));
		}
		return deleted;
	}

	private static void requireValid(String name) {
		if (!isValidName(name)) {
			throw new IllegalArgumentException("'" + name + "' is not a valid name: use 1 to " + MAX_NAME_LENGTH + " characters a-z, 0-9, _ or -");
		}
	}
}
