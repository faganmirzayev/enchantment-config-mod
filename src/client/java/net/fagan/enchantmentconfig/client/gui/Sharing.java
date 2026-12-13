package net.fagan.enchantmentconfig.client.gui;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.Identifier;

import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.config.BalanceWarnings;
import net.fagan.enchantmentconfig.config.ConfigCodec;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.network.ConfigSyncPayload;
import net.fagan.enchantmentconfig.preset.ConfigFolder;

/**
 * Client-side half of sharing: turns the synced server config into a string or a local file, and
 * reads strings and local files back for an {@code /enchconfig import} command. Nothing here
 * changes the server; the import itself is a command the server validates.
 */
public final class Sharing {
	private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

	private Sharing() { }

	/** The server's config with only real changes, so the string is short and portable. */
	public static String currentShareString() {
		return ConfigCodec.toShareString(ClientSyncedConfig.get().withoutDefaultEntries(ClientSyncedConfig.allDefaults()));
	}

	/**
	 * Writes the server's full config to this client's {@code config/enchanmentconfig/exports} folder.
	 *
	 * @return the name of the new file
	 */
	public static String exportToFile() throws IOException {
		String name = "export-" + LocalDateTime.now().format(FILE_TIME);
		ConfigFolder.EXPORTS.save(name, ClientSyncedConfig.get());
		return name;
	}

	/** Reads a local exported file as a share string, ready for the import command. */
	public static String fileAsShareString(String name) throws IOException {
		return ConfigCodec.toShareString(ConfigFolder.EXPORTS.load(name).withoutDefaultEntries(ClientSyncedConfig.allDefaults()));
	}

	/** Whether a share string is short enough to send as a command. */
	public static boolean fitsCommand(String shareString) {
		return shareString.length() <= ConfigCommandSender.MAX_IMPORT_LENGTH;
	}

	/** The balance warnings a config would have once applied on this server. */
	public static List<BalanceWarnings.Warning> warningsFor(ConfigData config) {
		Map<Identifier, EnchantmentSettings> defaults = ClientSyncedConfig.allDefaults();
		return BalanceWarnings.check(config.withDefaultEntries(defaults), Sharing::defaultMaxLevel);
	}

	public static List<BalanceWarnings.Warning> currentWarnings() {
		return BalanceWarnings.check(ClientSyncedConfig.get(), Sharing::defaultMaxLevel);
	}

	private static Integer defaultMaxLevel(Identifier id) {
		ConfigSyncPayload.DataPackValues values = ClientSyncedConfig.defaults(id);
		return values == null ? null : values.maxLevel();
	}
}
