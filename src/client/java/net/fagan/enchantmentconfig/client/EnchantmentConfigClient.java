package net.fagan.enchantmentconfig.client;

import net.fabricmc.api.ClientModInitializer;

/** Client entrypoint: only receives the server's config; the client never owns or edits config state. */
public class EnchantmentConfigClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientSyncedConfig.register();
		ClientEnchantPreview.register();
	}
}
