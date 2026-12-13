package net.fagan.enchantmentconfig.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.enchantment.Enchantment;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.config.ConfigManager;

/** Small assertion and file helpers shared by the gametests. */
final class TestSupport {
	private TestSupport() { }

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
		EnchantmentConfig.LOGGER.info("[gametest] PASS: {}", message);
	}

	static Path configPath() {
		return ConfigManager.path();
	}

	static String readConfig() {
		try {
			return Files.readString(configPath(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static JsonObject readConfigJson() {
		return JsonParser.parseString(readConfig()).getAsJsonObject();
	}

	static void writeConfig(String content) {
		try {
			Files.writeString(configPath(), content, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static void deleteConfigFiles() {
		try {
			Files.deleteIfExists(configPath());
			Files.deleteIfExists(configPath().resolveSibling(configPath().getFileName() + ".v0.bak"));
			Files.deleteIfExists(configPath().resolveSibling(configPath().getFileName() + ".v1.bak"));
			Files.deleteIfExists(configPath().resolveSibling(configPath().getFileName() + ".v2.bak"));
			Files.deleteIfExists(configPath().resolveSibling(configPath().getFileName() + ".v3.bak"));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static Holder<Enchantment> enchantment(RegistryAccess access, ResourceKey<Enchantment> key) {
		return access.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
	}

	static Identifier mc(String path) {
		return Identifier.withDefaultNamespace(path);
	}
}
