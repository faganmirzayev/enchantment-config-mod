package net.fagan.enchantmentconfig.network;

import io.netty.buffer.Unpooled;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;

/**
 * Sends the server's config to clients: once per connection during the configuration phase, so the
 * client has it before entering the world, and to everyone in game whenever the snapshot changes
 * (file reload, data-pack reload, command edit).
 *
 * <p>Clients without the mod never advertise the channel, so {@code canSend} is false and they are
 * simply skipped; the server keeps enforcing every rule itself.
 */
public final class ConfigSync {
	private static volatile @Nullable MinecraftServer server;
	private static volatile @Nullable ConfigData lastOversized;

	private ConfigSync() { }

	public static void register() {
		// Common code: both sides must know the type so the client can decode it. Clientbound only.
		PayloadTypeRegistry.clientboundConfiguration().registerLarge(ConfigSyncPayload.TYPE, ConfigSyncPayload.CODEC, ConfigSyncPayload.MAX_SIZE);
		PayloadTypeRegistry.clientboundPlay().registerLarge(ConfigSyncPayload.TYPE, ConfigSyncPayload.CODEC, ConfigSyncPayload.MAX_SIZE);

		ServerConfigurationConnectionEvents.CONFIGURE.register((listener, srv) -> {
			if (ServerConfigurationNetworking.canSend(listener, ConfigSyncPayload.TYPE)) {
				ServerConfigurationNetworking.send(listener, sendable(ConfigSyncPayload.of(ConfigManager.get())));
			}
		});

		ServerLifecycleEvents.SERVER_STARTING.register(srv -> server = srv);
		ServerLifecycleEvents.SERVER_STOPPED.register(srv -> server = null);
		ConfigManager.addListener(ConfigSync::broadcast);
	}

	/** Sends the current config to everyone again, for changes outside the snapshot such as the preset list. */
	public static void resync() {
		broadcast(ConfigManager.get());
	}

	private static void broadcast(ConfigData config) {
		MinecraftServer srv = server;
		if (srv == null) {
			return; // Still loading the world; joining players get the config during configuration.
		}

		srv.execute(() -> {
			// Send the latest snapshot, not the one captured when the task was queued.
			ConfigSyncPayload payload = sendable(ConfigSyncPayload.of(ConfigManager.get()));
			int sent = 0;
			for (ServerPlayer player : PlayerLookup.all(srv)) {
				if (ServerPlayNetworking.canSend(player, ConfigSyncPayload.TYPE)) {
					ServerPlayNetworking.send(player, payload);
					sent++;
				}
			}
			EnchantmentConfig.LOGGER.debug("Synced config to {} player(s)", sent);
		});
	}

	/** The size of the encoded payload in bytes. */
	public static int encodedSize(ConfigSyncPayload payload) {
		FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
		try {
			ConfigSyncPayload.CODEC.encode(buf, payload);
			return buf.readableBytes();
		} finally {
			buf.release();
		}
	}

	/**
	 * The payload itself, or the "too large" notice when even compressed it does not fit in one packet.
	 * Sending an oversized packet would disconnect every player with an encoder error (seen in
	 * testing). With the notice, clients drop their copy and fall back to vanilla predictions, while
	 * the server keeps enforcing every rule. Logged once per oversized snapshot.
	 */
	private static ConfigSyncPayload sendable(ConfigSyncPayload payload) {
		byte[] body = ConfigSyncPayload.compressedBody(payload);
		if (body != null && body.length + 16 <= ConfigSyncPayload.MAX_SIZE) { // 16: protocol, flag and length prefix
			return payload;
		}
		if (payload.config() != lastOversized) {
			lastOversized = payload.config();
			EnchantmentConfig.LOGGER.error("Enchantment Config: the config is too large to send to clients ({}, the limit is {} bytes). "
					+ "The server still applies it, but clients show vanilla predictions (anvil cost, tooltips, GUI). "
					+ "Shorten the supported_items/conflicts lists to fix this.",
					body == null ? "over " + ConfigSyncPayload.MAX_BODY_SIZE + " bytes uncompressed" : body.length + " bytes compressed",
					ConfigSyncPayload.MAX_SIZE);
		}
		return ConfigSyncPayload.tooLarge();
	}
}
