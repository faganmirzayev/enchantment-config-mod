package net.fagan.enchantmentconfig.config;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * The config that query-time rules (conflicts, supported items) must follow in this JVM.
 *
 * <p>When a logical server runs here (dedicated, or integrated in singleplayer/LAN host), that is the
 * server's own snapshot. Otherwise this is a client connected to a remote server, and the rules
 * follow the copy the server synced, installed by the client entrypoint as a supplier so that common
 * code never touches client classes. With no source installed (dedicated server) or nothing synced
 * (server without the mod), it is {@link ConfigData#EMPTY}: vanilla behavior.
 */
public final class EffectiveConfig {
	private static volatile Supplier<ConfigData> remoteSource = () -> ConfigData.EMPTY;

	private EffectiveConfig() { }

	public static ConfigData get() {
		return ConfigManager.isActive() ? ConfigManager.get() : remoteSource.get();
	}

	/** Installs where the server-synced copy is read from; called once by the client entrypoint. */
	public static void setRemoteSource(Supplier<ConfigData> source) {
		remoteSource = Objects.requireNonNull(source);
	}
}
