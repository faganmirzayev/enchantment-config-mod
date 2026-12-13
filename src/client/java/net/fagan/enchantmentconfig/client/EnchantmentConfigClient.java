package net.fagan.enchantmentconfig.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import net.minecraft.client.KeyMapping;

import net.fagan.enchantmentconfig.client.gui.ConfigScreens;

/**
 * Client entrypoint: receives the server's config and offers the config screen. The client never
 * owns config state; the screen only sends commands for the server to validate and apply.
 */
public class EnchantmentConfigClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientSettings.load();
		ClientSyncedConfig.register();
		BookTooltips.register();
		ClientEnchantPreview.register();

		// Unbound by default so it cannot clash with other mods; Mod Menu's config button is the other way in.
		KeyMapping openConfig = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.enchanmentconfig.open_config",
				InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (openConfig.consumeClick()) {
				if (client.gui.screen() == null) {
					client.gui.setScreen(ConfigScreens.listScreen(null));
				}
			}
		});
	}
}
