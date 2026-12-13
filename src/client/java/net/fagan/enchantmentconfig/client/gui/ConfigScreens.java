package net.fagan.enchantmentconfig.client.gui;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.client.gui.yacl.EnchantmentScreenFactory;
import net.fagan.enchantmentconfig.client.gui.yacl.GlobalScreenFactory;

/**
 * Entry points of the config GUI, and the one place that decides whether YACL is there. YACL is
 * optional ("suggests"), so its classes are only touched after {@link #hasYacl()} says it is loaded.
 */
public final class ConfigScreens {
	/** YACL's mod id (from its fabric.mod.json), not its project name. */
	private static final String YACL_MOD_ID = "yet_another_config_lib_v3";

	private ConfigScreens() { }

	public static Screen listScreen(@Nullable Screen parent) {
		return new EnchantmentListScreen(parent);
	}

	public static boolean hasYacl() {
		return FabricLoader.getInstance().isModLoaded(YACL_MOD_ID);
	}

	static Screen enchantmentScreen(Screen parent, EnchantmentInfo info) {
		return EnchantmentScreenFactory.create(parent, info);
	}

	static Screen globalScreen(Screen parent) {
		return GlobalScreenFactory.create(parent);
	}

	static void showYaclMissing(Screen parent) {
		Minecraft.getInstance().gui.setScreen(new AlertScreen(() -> Minecraft.getInstance().gui.setScreen(parent),
				Component.literal("YACL is not installed"),
				Component.literal("Install YetAnotherConfigLib (YACL) to view and edit enchantment settings. The list and reset still work without it.")));
	}
}
