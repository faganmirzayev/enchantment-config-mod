package net.fagan.enchantmentconfig.gametest;

import static net.fagan.enchantmentconfig.gametest.TestSupport.check;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EffectiveConfig;

/**
 * Joins an external server that does not have the mod (a plain vanilla server) and checks the
 * client falls back to vanilla rules. Needs {@code ENCHCONFIG_VANILLA_SERVER=host:port}; skipped otherwise.
 */
public class ServerWithoutModTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		String address = System.getenv("ENCHCONFIG_VANILLA_SERVER");
		if (address == null || address.isBlank()) {
			EnchantmentConfig.LOGGER.warn("[gametest] SKIPPED ServerWithoutModTest: set ENCHCONFIG_VANILLA_SERVER=host:port to run it");
			return;
		}

		context.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
				new ServerData("vanilla", address, ServerData.Type.OTHER), false, null));
		context.waitFor(mc -> mc.level != null && mc.player != null, 1200);
		context.waitTicks(40);

		check(context.computeOnClient(mc -> ClientSyncedConfig.status()) == ClientSyncedConfig.Status.SERVER_WITHOUT_MOD,
				"client detected that the server has no Enchantment Config");
		check(context.computeOnClient(mc -> ClientSyncedConfig.get()).equals(ConfigData.EMPTY), "client copy stays empty");
		check(!ConfigManager.isActive(), "no logical server owns the config in this JVM");
		check(context.computeOnClient(mc -> EffectiveConfig.get()).equals(ConfigData.EMPTY), "effective client rules are vanilla (empty config)");

		context.runOnClient(mc -> {
			mc.level.disconnect(Component.literal("Test done"));
			mc.disconnectWithSavingScreen();
		});
		context.waitFor(mc -> mc.level == null);
		context.waitTicks(2);
		context.setScreen(TitleScreen::new);
	}
}
