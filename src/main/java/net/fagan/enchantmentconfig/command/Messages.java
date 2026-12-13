package net.fagan.enchantmentconfig.command;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Command replies as translation keys under {@code enchanmentconfig.command.}. The English text is
 * also sent as the fallback, because the server never translates and players without the mod
 * (or the server console) have no lang file for these keys. Keep it identical to en_us.json.
 */
final class Messages {
	private static final String PREFIX = "enchanmentconfig.command.";

	private Messages() { }

	static MutableComponent tr(String key, String fallback, Object... args) {
		return Component.translatableWithFallback(PREFIX + key, fallback, args);
	}
}
