package net.fagan.enchantmentconfig.client.gui;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Every GUI string is a translation key under {@code enchanmentconfig.gui.}; see en_us.json. */
public final class GuiText {
	private static final String PREFIX = "enchanmentconfig.gui.";

	private GuiText() { }

	public static MutableComponent t(String key, Object... args) {
		return Component.translatable(PREFIX + key, args);
	}
}
