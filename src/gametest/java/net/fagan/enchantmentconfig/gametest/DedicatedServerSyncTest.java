package net.fagan.enchantmentconfig.gametest;

import static net.fagan.enchantmentconfig.gametest.TestSupport.check;
import static net.fagan.enchantmentconfig.gametest.TestSupport.mc;

import java.util.concurrent.atomic.AtomicBoolean;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;

/** Dedicated server: sync on join, op-only edits, and broadcast after an op's change. */
public class DedicatedServerSyncTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		TestSupport.deleteConfigFiles();

		try (TestDedicatedServerContext server = context.worldBuilder().createServer();
				TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForClientboundPackets();
			check(context.computeOnClient(mc -> ClientSyncedConfig.status()) == ClientSyncedConfig.Status.RECEIVED,
					"client received the config from the dedicated server during configuration");
			ConfigData initial = server.computeOnServer(s -> ConfigManager.get());
			check(!initial.enchantments().isEmpty() && context.computeOnClient(mc -> ClientSyncedConfig.get()).equals(initial),
					"client copy equals dedicated server config");

			ServerPlayer player = server.computeOnServer(s -> connection.getServerPlayer());
			String name = player.nameAndId().name();
			check(!server.computeOnServer(s -> s.getPlayerList().isOp(player.nameAndId())), "test player starts as non-op");

			// --- non-op: read commands work, write commands are refused ---
			check(runAsPlayer(server, player, "enchconfig list"), "non-op can run /enchconfig list");
			check(runAsPlayer(server, player, "enchconfig get minecraft:sharpness max_level"), "non-op can run /enchconfig get");
			check(!runAsPlayer(server, player, "enchconfig set minecraft:sharpness weight 4"), "non-op cannot run /enchconfig set");
			check(!runAsPlayer(server, player, "enchconfig reset all"), "non-op cannot run /enchconfig reset");
			check(!runAsPlayer(server, player, "enchconfig reload"), "non-op cannot run /enchconfig reload");

			// The same through the real network path: the client sends the command packet.
			context.runOnClient(mc -> mc.getConnection().sendCommand("enchconfig set minecraft:sharpness weight 4"));
			connection.waitForServerboundPackets();
			check(server.computeOnServer(s -> ConfigManager.get()).equals(initial), "non-op command sent over the network changed nothing");

			// --- op: edits work and are broadcast ---
			server.runCommand("op " + name);
			check(runAsPlayer(server, player, "enchconfig set minecraft:sharpness weight 4"), "op can run /enchconfig set");
			EnchantmentSettings sharpness = server.computeOnServer(s -> ConfigManager.get().get(mc("sharpness")));
			check(sharpness != null && Integer.valueOf(4).equals(sharpness.weight()), "op's change is saved (sharpness weight 4)");
			connection.waitForClientboundPackets();
			context.waitFor(mc -> ClientSyncedConfig.get().equals(ConfigManager.get()), 200);
			check(true, "op's change was broadcast to the client");
			check(runAsPlayer(server, player, "enchconfig reload"), "op can run /enchconfig reload");
			server.runCommand("deop " + name);
		}

		check(context.computeOnClient(mc -> ClientSyncedConfig.status()) == ClientSyncedConfig.Status.DISCONNECTED
				&& context.computeOnClient(mc -> ClientSyncedConfig.get()).equals(ConfigData.EMPTY), "client copy is cleared on disconnect");
		TestSupport.deleteConfigFiles();
	}

	/** Runs a command as the connected player (real permissions) and reports whether it succeeded. */
	private static boolean runAsPlayer(TestDedicatedServerContext server, ServerPlayer player, String command) {
		return server.computeOnServer(s -> {
			AtomicBoolean success = new AtomicBoolean(false);
			execute(s, player, command, success);
			return success.get();
		});
	}

	private static void execute(MinecraftServer server, ServerPlayer player, String command, AtomicBoolean success) {
		server.getCommands().performPrefixedCommand(
				player.createCommandSourceStack().withSuppressedOutput().withCallback((ok, result) -> success.set(ok)), command);
	}
}
