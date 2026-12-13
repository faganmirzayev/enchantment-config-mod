package net.fagan.enchantmentconfig.config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * The one config format, shared by the config file, presets, exported files and share strings.
 * Everything goes through the same migrator and lenient parser as the config file, so a preset or
 * string from an older mod version still loads.
 *
 * <p>A share string is {@value #SHARE_PREFIX} followed by the compact JSON, gzipped and encoded as
 * URL-safe base64 without padding, so it survives chat, forums and command arguments.
 */
public final class ConfigCodec {
	public static final String SHARE_PREFIX = "EC1:";
	/** Bounds decompression, so a crafted string cannot exhaust memory. A full modpack config is far smaller. */
	private static final int MAX_JSON_BYTES = 4 * 1024 * 1024;

	private ConfigCodec() { }

	/** Writes a config document to {@code path} (pretty-printed, atomically). */
	public static void writeFile(Path path, ConfigData data) throws IOException {
		ConfigLoader.write(path, data);
	}

	/**
	 * Reads a config document from {@code path}.
	 *
	 * @throws IOException              if the file cannot be read
	 * @throws IllegalArgumentException if it is not a valid config document
	 */
	public static ConfigData readFile(Path path) throws IOException {
		if (Files.size(path) > MAX_JSON_BYTES) {
			throw new IllegalArgumentException("file is larger than " + MAX_JSON_BYTES + " bytes");
		}
		return switch (ConfigLoader.read(path)) {
			case ConfigLoader.Result.Loaded loaded -> loaded.data();
			case ConfigLoader.Result.Malformed malformed -> throw new IllegalArgumentException(malformed.reason());
			case ConfigLoader.Result.Missing missing -> throw new IOException(path.getFileName() + " does not exist");
		};
	}

	public static String toShareString(ConfigData data) {
		byte[] json = ConfigLoader.toJson(data).toString().getBytes(StandardCharsets.UTF_8);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
			gzip.write(json);
		} catch (IOException e) {
			throw new UncheckedIOException(e); // In-memory streams do not fail.
		}
		return SHARE_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
	}

	/**
	 * Decodes a share string; surrounding whitespace is ignored.
	 *
	 * @throws IllegalArgumentException with a short reason if it is not a valid share string
	 */
	public static ConfigData fromShareString(String text) {
		String trimmed = text.strip();
		if (!trimmed.startsWith(SHARE_PREFIX)) {
			throw new IllegalArgumentException("not an Enchantment Config string (it must start with " + SHARE_PREFIX + ")");
		}

		byte[] compressed;
		try {
			compressed = Base64.getUrlDecoder().decode(trimmed.substring(SHARE_PREFIX.length()));
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("the string is damaged (invalid base64)");
		}

		JsonElement root;
		try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
			byte[] json = in.readNBytes(MAX_JSON_BYTES + 1);
			if (json.length > MAX_JSON_BYTES) {
				throw new IllegalArgumentException("the string expands to more than " + MAX_JSON_BYTES + " bytes");
			}
			root = JsonParser.parseString(new String(json, StandardCharsets.UTF_8));
		} catch (IOException | JsonParseException e) {
			throw new IllegalArgumentException("the string is damaged (" + e.getMessage() + ")");
		}

		return fromJson(root, "share string");
	}

	/** Migrates and parses a config document; {@code origin} names it in log messages. */
	public static ConfigData fromJson(JsonElement root, String origin) {
		return switch (ConfigLoader.parse(root, origin)) {
			case ConfigLoader.Result.Loaded loaded -> loaded.data();
			case ConfigLoader.Result.Malformed malformed -> throw new IllegalArgumentException(malformed.reason());
			case ConfigLoader.Result.Missing missing -> throw new IllegalStateException("parse never reports a missing file");
		};
	}

	public static JsonObject toJson(ConfigData data) {
		return ConfigLoader.toJson(data);
	}
}
