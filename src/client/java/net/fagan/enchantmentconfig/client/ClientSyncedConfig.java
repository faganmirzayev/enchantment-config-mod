package net.fagan.enchantmentconfig.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.EffectiveConfig;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.network.ConfigSyncPayload;

/**
 * Read-only, in-memory copy of the config of the server this client is connected to.
 *
 * <p>It is only ever replaced by a server packet and is cleared on disconnect; the client never reads
 * its own config file for this and never sends anything back. A server without the mod (or with an
 * incompatible protocol) leaves it empty, which means vanilla rules on the client.
 */
public final class ClientSyncedConfig {
	/** Where the current copy came from. */
	public enum Status {
		DISCONNECTED,
		/** Connecting; the server has not sent a config yet. */
		AWAITING,
		RECEIVED,
		SERVER_WITHOUT_MOD,
		UNSUPPORTED_PROTOCOL,
		/** The server runs the mod, but its config is too large to send. */
		TOO_LARGE
	}

	private static volatile ConfigData config = ConfigData.EMPTY;
	private static volatile Map<Identifier, ConfigSyncPayload.DataPackValues> defaults = Map.of();
	private static volatile List<String> presets = List.of();
	private static volatile Status status = Status.DISCONNECTED;
	private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

	private ClientSyncedConfig() { }

	public static ConfigData get() {
		return config;
	}

	/** The data pack max level and weight of an enchantment on this server, or null if the server did not load it. */
	public static ConfigSyncPayload.@Nullable DataPackValues defaults(Identifier id) {
		return defaults.get(id);
	}

	/** Every enchantment's data pack max level and weight, in the form the config model uses for defaults. */
	public static Map<Identifier, EnchantmentSettings> allDefaults() {
		Map<Identifier, EnchantmentSettings> all = new LinkedHashMap<>();
		defaults.forEach((id, values) -> all.put(id, EnchantmentSettings.of(values.maxLevel(), values.weight())));
		return all;
	}

	/** The names of the server's saved (user) presets. */
	public static List<String> presets() {
		return presets;
	}

	/** Runs on the client thread after every config the server sends, and after a disconnect. */
	public static void addListener(Runnable listener) {
		LISTENERS.add(listener);
	}

	public static void removeListener(Runnable listener) {
		LISTENERS.remove(listener);
	}

	public static Status status() {
		return status;
	}

	static void register() {
		EffectiveConfig.setRemoteSource(ClientSyncedConfig::get, ClientSyncedConfig::isClientThread);

		ClientConfigurationConnectionEvents.INIT.register((listener, client) -> reset(Status.AWAITING));
		ClientConfigurationNetworking.registerGlobalReceiver(ConfigSyncPayload.TYPE, (payload, context) -> accept(payload));
		ClientPlayNetworking.registerGlobalReceiver(ConfigSyncPayload.TYPE, (payload, context) -> accept(payload));

		// The server sends the config during configuration, so by the time play starts it is either here or not coming.
		ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> {
			if (status == Status.AWAITING) {
				status = Status.SERVER_WITHOUT_MOD;
				EnchantmentConfig.LOGGER.info("This server does not run Enchantment Config; using vanilla enchantment rules on the client");
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> reset(Status.DISCONNECTED));
		ClientConfigurationConnectionEvents.DISCONNECT.register((listener, client) -> reset(Status.DISCONNECTED));
	}

	private static boolean isClientThread() {
		Minecraft client = Minecraft.getInstance();
		return client != null && client.isSameThread();
	}

	private static void accept(ConfigSyncPayload payload) {
		if (payload.isTooLarge()) {
			EnchantmentConfig.LOGGER.warn("The server's Enchantment Config is too large to send; using vanilla enchantment rules for predictions on the client");
			reset(Status.TOO_LARGE);
			return;
		}
		if (payload.config() == null) {
			EnchantmentConfig.LOGGER.warn("Server sent Enchantment Config sync protocol {}, this client understands {}; using vanilla enchantment rules on the client",
					payload.protocol(), ConfigSyncPayload.PROTOCOL);
			reset(Status.UNSUPPORTED_PROTOCOL);
			return;
		}

		config = payload.config();
		defaults = payload.defaults();
		presets = payload.presets();
		status = Status.RECEIVED;
		notifyListeners();
		EnchantmentConfig.LOGGER.info("Received Enchantment Config from server: {} entries, {} disabled, no_conflicts={}",
				config.enchantments().size(), config.disabledIds().size(), config.noConflicts());
	}

	private static void reset(Status newStatus) {
		config = ConfigData.EMPTY;
		defaults = Map.of();
		presets = List.of();
		status = newStatus;
		notifyListeners();
	}

	private static void notifyListeners() {
		// Receivers and connection events may run off-thread; screens must only be touched on the client thread.
		Minecraft client = Minecraft.getInstance();
		if (client != null && !LISTENERS.isEmpty()) {
			client.execute(() -> LISTENERS.forEach(Runnable::run));
		}
	}
}
