package net.fagan.enchantmentconfig.gametest;

import static net.fagan.enchantmentconfig.gametest.TestSupport.check;
import static net.fagan.enchantmentconfig.gametest.TestSupport.enchantment;
import static net.fagan.enchantmentconfig.gametest.TestSupport.mc;

import java.nio.file.Files;

import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;

import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import net.fagan.enchantmentconfig.apply.ConflictRules;
import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;

/**
 * Singleplayer (integrated server): file generation, sync to the local client, each setting type,
 * reload broadcast, malformed files, migration and newer-format files.
 */
public class SingleplayerConfigTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		TestSupport.deleteConfigFiles();
		TestWorldSave save;

		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForClientboundPackets();
			save = sp.getWorldSave();

			// --- missing file -> generated with data-pack (vanilla) defaults ---
			check(Files.exists(TestSupport.configPath()), "missing config file is generated on world load");
			JsonObject root = TestSupport.readConfigJson();
			check(root.get("config_version").getAsInt() == 4, "generated file has config_version 4");
			check(root.getAsJsonObject("anvil").get("too_expensive_cap").getAsInt() == 40
					&& root.getAsJsonObject("anvil").get("same_level_upgrade").getAsBoolean()
					&& !root.getAsJsonObject("grindstone").get("transfer_to_book").getAsBoolean(),
					"generated file has vanilla anvil/grindstone sections: " + root.get("anvil") + " " + root.get("grindstone"));
			JsonObject table = root.getAsJsonObject("enchanting_table");
			check(table.get("lapis_cost_3").getAsInt() == 3 && table.get("level_cost_1").getAsInt() == 1
					&& table.get("bookshelf_cap").getAsInt() == 15 && table.get("max_enchantments").getAsInt() == 0
					&& !table.get("show_all_enchantments").getAsBoolean(),
					"generated file has a vanilla enchanting_table section: " + table);
			check(root.getAsJsonObject("existing_items").get("policy").getAsString().equals("leave"), "generated file has existing_items policy leave");
			check(root.getAsJsonObject("enchantability").getAsJsonObject("items").isEmpty()
					&& root.getAsJsonObject("enchantability").getAsJsonObject("materials").isEmpty(), "generated file has no enchantability overrides");
			JsonObject sharpness = root.getAsJsonObject("enchantments").getAsJsonObject("minecraft:sharpness");
			check(sharpness.get("max_level").getAsInt() == 5 && sharpness.get("weight").getAsInt() == 10,
					"generated sharpness entry has vanilla max_level 5 / weight 10: " + sharpness);

			// --- sync on join ---
			check(context.computeOnClient(mc -> ClientSyncedConfig.status()) == ClientSyncedConfig.Status.RECEIVED, "local client received the config");
			assertClientMatchesServer(context, server);

			// --- conflict (applies immediately, synced) ---
			server.runCommand("enchconfig set minecraft:sharpness conflicts_add minecraft:unbreaking");
			sp.getConnection().waitForClientboundPackets();
			check(!server.computeOnServer(s -> Enchantment.areCompatible(
					enchantment(s.registryAccess(), Enchantments.SHARPNESS), enchantment(s.registryAccess(), Enchantments.UNBREAKING))),
					"server: sharpness and unbreaking now conflict");
			assertClientMatchesServer(context, server);
			check(Boolean.FALSE.equals(context.computeOnClient(mc -> ConflictRules.areCompatible(ClientSyncedConfig.get(),
					enchantment(mc.level.registryAccess(), Enchantments.SHARPNESS), enchantment(mc.level.registryAccess(), Enchantments.UNBREAKING)))),
					"client: synced copy also reports the conflict");

			// --- disable (applied by the data-pack reload the command triggers; tags reach the client) ---
			check(server.computeOnServer(s -> enchantment(s.registryAccess(), Enchantments.EFFICIENCY).is(EnchantmentTags.IN_ENCHANTING_TABLE)),
					"efficiency starts in #in_enchanting_table");
			server.runCommand("enchconfig set minecraft:efficiency enabled false");
			server.waitFor(s -> !enchantment(s.registryAccess(), Enchantments.EFFICIENCY).is(EnchantmentTags.IN_ENCHANTING_TABLE), 600);
			check(true, "server: disabled efficiency removed from #in_enchanting_table");
			context.waitFor(mc -> !enchantment(mc.level.registryAccess(), Enchantments.EFFICIENCY).is(EnchantmentTags.IN_ENCHANTING_TABLE), 600);
			check(true, "client: synced tags no longer list efficiency");
			sp.getConnection().waitForClientboundPackets();
			assertClientMatchesServer(context, server);

			// --- max level / weight: saved now, applied on restart ---
			server.runCommand("enchconfig set minecraft:sharpness max_level 7");
			server.runCommand("enchconfig set minecraft:sharpness weight 3");
			check(server.computeOnServer(s -> enchantment(s.registryAccess(), Enchantments.SHARPNESS).value().getMaxLevel()) == 5,
					"max_level is not hot-applied (still 5 before restart)");
		}

		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForClientboundPackets();
			check(server.computeOnServer(s -> enchantment(s.registryAccess(), Enchantments.SHARPNESS).value().getMaxLevel()) == 7,
					"server: sharpness max_level 7 after restart");
			check(server.computeOnServer(s -> enchantment(s.registryAccess(), Enchantments.SHARPNESS).value().getWeight()) == 3,
					"server: sharpness weight 3 after restart");
			check(context.computeOnClient(mc -> enchantment(mc.level.registryAccess(), Enchantments.SHARPNESS).value().getMaxLevel()) == 7,
					"client: synced registry has sharpness max_level 7");
			check(!server.computeOnServer(s -> enchantment(s.registryAccess(), Enchantments.EFFICIENCY).is(EnchantmentTags.IN_ENCHANTING_TABLE)),
					"disabled efficiency stays out of #in_enchanting_table after restart");
			assertClientMatchesServer(context, server);

			// --- hand edit + /enchconfig reload is broadcast ---
			JsonObject root = TestSupport.readConfigJson();
			root.addProperty("no_conflicts", true);
			TestSupport.writeConfig(root.toString());
			server.runCommand("enchconfig reload");
			sp.getConnection().waitForClientboundPackets();
			check(ConfigManager.get().noConflicts(), "server: reload picked up no_conflicts=true");
			context.waitFor(mc -> ClientSyncedConfig.get().noConflicts(), 200);
			check(true, "client: reload was broadcast (no_conflicts=true)");
			check(server.computeOnServer(s -> Enchantment.areCompatible(
					enchantment(s.registryAccess(), Enchantments.SHARPNESS), enchantment(s.registryAccess(), Enchantments.SMITE))),
					"no_conflicts makes sharpness + smite compatible");

			// --- malformed file: previous settings kept, file never overwritten, edits refused ---
			ConfigData before = ConfigManager.get();
			String garbage = "{ this is : not json";
			TestSupport.writeConfig(garbage);
			server.runCommand("enchconfig reload");
			server.runCommand("enchconfig set minecraft:sharpness weight 9");
			check(ConfigManager.get().equals(before), "malformed file: previous settings stay active");
			check(TestSupport.readConfig().equals(garbage), "malformed file is not overwritten (by reload or by set)");
			check(!ConfigManager.isFileWritable(), "malformed file marks the config read-only");
			check(context.computeOnClient(mc -> ClientSyncedConfig.get()).equals(before), "client keeps the last valid config");

			// --- version 0 (phase-1) file is migrated with a backup ---
			TestSupport.writeConfig("{\"no_conflicts\": false, \"enchantments\": {\"minecraft:sharpness\": {\"weight\": 2}}}");
			server.runCommand("enchconfig reload");
			sp.getConnection().waitForClientboundPackets();
			check(TestSupport.readConfigJson().get("config_version").getAsInt() == 4, "v0 file rewritten as config_version 4");
			check(Files.exists(TestSupport.configPath().resolveSibling(TestSupport.configPath().getFileName() + ".v0.bak")), "v0 file backed up to .v0.bak");
			EnchantmentSettings migrated = ConfigManager.get().get(mc("sharpness"));
			check(migrated != null && Integer.valueOf(2).equals(migrated.weight()), "migrated settings are loaded (sharpness weight 2)");
			check(ConfigManager.isFileWritable(), "migrated file is writable again");
			assertClientMatchesServer(context, server);

			// --- newer format: loaded, but never overwritten ---
			String newer = "{\"config_version\": 99, \"no_conflicts\": true, \"enchantments\": {}}";
			TestSupport.writeConfig(newer);
			server.runCommand("enchconfig reload");
			server.runCommand("enchconfig set minecraft:sharpness weight 9");
			check(ConfigManager.get().noConflicts(), "newer-format file is still loaded");
			check(!ConfigManager.isFileWritable() && TestSupport.readConfig().equals(newer), "newer-format file is not overwritten");
		}

		TestSupport.deleteConfigFiles();
	}

	private static void assertClientMatchesServer(ClientGameTestContext context, TestServerContext server) {
		ConfigData serverConfig = server.computeOnServer(s -> ConfigManager.get());
		ConfigData clientConfig = context.computeOnClient(mc -> ClientSyncedConfig.get());
		check(!serverConfig.enchantments().isEmpty() && clientConfig.equals(serverConfig),
				"client copy equals server config (" + clientConfig.enchantments().size() + " entries)");
	}
}
