package net.fagan.enchantmentconfig.client.gui;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Adds a config button to Mod Menu's entry for this mod. Mod Menu only loads this entrypoint when it
 * is installed, so the mod has no hard dependency on it.
 */
public class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return ConfigScreens::listScreen;
	}
}
