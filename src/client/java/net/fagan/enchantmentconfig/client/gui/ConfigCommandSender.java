package net.fagan.enchantmentconfig.client.gui;

import java.math.BigDecimal;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.Permissions;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.client.ClientSyncedConfig;

/**
 * The GUI's only way to change anything: it turns an edit into the same {@code /enchconfig} command
 * an op would type. The server parses, validates, checks permission, saves and re-syncs; the client
 * never writes config state itself, and the screen updates when the new sync arrives.
 */
public final class ConfigCommandSender {
	private ConfigCommandSender() { }

	/**
	 * Whether this player may edit: connected to a server that sent its config, and holding the
	 * gamemaster permission the {@code set}/{@code reset} commands require. Only a UI hint; the
	 * server checks again for every command.
	 */
	public static boolean canEdit() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null
				&& ClientSyncedConfig.status() == ClientSyncedConfig.Status.RECEIVED
				&& player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	public static void setEnchantment(Identifier enchantment, String setting, Object value) {
		send("enchconfig set " + enchantment + " " + setting + " " + format(value));
	}

	public static void setGlobal(String section, String key, Object value) {
		send("enchconfig set " + section + " " + key + " " + format(value));
	}

	public static void resetEnchantment(Identifier enchantment) {
		send("enchconfig reset " + enchantment);
	}

	public static void resetAll() {
		send("enchconfig reset all");
	}

	public static void applyPreset(String name) {
		send("enchconfig preset apply " + name);
	}

	public static void savePreset(String name) {
		send("enchconfig preset save " + name);
	}

	public static void deletePreset(String name) {
		send("enchconfig preset delete " + name);
	}

	/** Longest share string that still fits a command packet, together with its command prefix. */
	public static final int MAX_IMPORT_LENGTH = 32767 - "enchconfig import string ".length();

	public static void importString(String shareString) {
		send("enchconfig import string " + shareString);
	}

	private static void send(String command) {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (connection == null || !canEdit()) {
			EnchantmentConfig.LOGGER.warn("Not sending '/{}': not connected or not allowed to edit", command);
			return;
		}
		EnchantmentConfig.LOGGER.debug("Config screen sends '/{}'", command);
		connection.sendCommand(command);
	}

	/** Doubles without exponent notation or a locale's decimal comma, which the command parser rejects. */
	static String format(Object value) {
		return value instanceof Double d ? BigDecimal.valueOf(d).stripTrailingZeros().toPlainString() : value.toString();
	}
}
