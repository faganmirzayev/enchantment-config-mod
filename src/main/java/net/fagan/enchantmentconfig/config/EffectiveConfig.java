package net.fagan.enchantmentconfig.config;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * The config that query-time rules (conflicts, supported items, anvil, grindstone) must follow on
 * the current thread.
 *
 * <p>Server threads follow the server's own snapshot. The client thread always follows the copy the
 * server synced, even when a logical server runs in the same JVM (singleplayer, LAN host, or an
 * in-process dedicated server in tests). That way the client's predictions, such as the anvil
 * cost it displays, come from exactly the data the server sent. The client entrypoint installs both
 * suppliers, so common code never touches client classes. With nothing installed (dedicated
 * server) or nothing synced (server without the mod), the client side is {@link ConfigData#EMPTY}:
 * vanilla behavior.
 */
public final class EffectiveConfig {
	private static volatile Supplier<ConfigData> remoteSource = () -> ConfigData.EMPTY;
	private static volatile BooleanSupplier onClientThread = () -> false;

	private EffectiveConfig() { }

	public static ConfigData get() {
		if (ConfigManager.isActive() && !onClientThread.getAsBoolean()) {
			return ConfigManager.get();
		}
		return remoteSource.get();
	}

	/**
	 * Installs where the server-synced copy is read from, and how to recognize the client thread;
	 * called once by the client entrypoint.
	 */
	public static void setRemoteSource(Supplier<ConfigData> source, BooleanSupplier isClientThread) {
		remoteSource = Objects.requireNonNull(source);
		onClientThread = Objects.requireNonNull(isClientThread);
	}
}
