package net.fagan.enchantmentconfig.gametest;

import static net.fagan.enchantmentconfig.gametest.TestSupport.check;
import static net.fagan.enchantmentconfig.gametest.TestSupport.mc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.gui.YACLScreen;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import net.fagan.enchantmentconfig.apply.DataPackDefaults;
import net.fagan.enchantmentconfig.client.ClientSettings;
import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.client.gui.ConfigCommandSender;
import net.fagan.enchantmentconfig.client.gui.EnchantmentInfo;
import net.fagan.enchantmentconfig.client.gui.PresetsScreen;
import net.fagan.enchantmentconfig.client.gui.Sharing;
import net.fagan.enchantmentconfig.client.gui.yacl.EnchantmentScreenFactory;
import net.fagan.enchantmentconfig.client.gui.yacl.GlobalScreenFactory;
import net.fagan.enchantmentconfig.config.AnvilSettings;
import net.fagan.enchantmentconfig.config.BalanceWarnings;
import net.fagan.enchantmentconfig.config.ConfigCodec;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantingTableSettings;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.config.ExistingItemPolicy;
import net.fagan.enchantmentconfig.config.LootCategory;
import net.fagan.enchantmentconfig.config.LootSettings;
import net.fagan.enchantmentconfig.config.MobEquipmentSettings;
import net.fagan.enchantmentconfig.preset.BuiltInPreset;
import net.fagan.enchantmentconfig.preset.ConfigFolder;

/**
 * Phase 7 against a dedicated server: share strings and the codec, balance warnings, built-in and
 * saved presets, export/import by file and by string (commands and GUI), the presets screen,
 * enchanted book descriptions, and that every GUI string and warning has a translation.
 */
public class PresetSharingTest implements FabricClientGameTest {
	private static final Identifier SHARPNESS = mc("sharpness");
	private static final Identifier MENDING = mc("mending");
	private static final String SAVED = "phase7_test";
	private static final String EXPORTED = "phase7_export";

	@Override
	public void runTest(ClientGameTestContext context) {
		TestSupport.deleteConfigFiles();
		deletePresetFiles();
		codec();
		warnings();

		try (TestDedicatedServerContext server = context.worldBuilder().createServer();
				TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForClientboundPackets();
			String name = server.computeOnServer(s -> connection.getServerPlayer().nameAndId().name());
			server.runCommand("op " + name);
			context.waitFor(mc -> ConfigCommandSender.canEdit(), 100);

			builtInPresets(context, server);
			savedPresets(context, server);
			exportImport(context, server, connection);
			presetsScreen(context, server, connection);
			translations(context);
			bookDescriptions(context);

			server.runCommand("enchconfig reset all");
			context.runOnClient(mc -> mc.gui.setScreen(null));
		}
		deletePresetFiles();
		TestSupport.deleteConfigFiles();
	}

	private static void codec() {
		ConfigData config = ConfigData.EMPTY.withNoConflicts(true)
				.withAnvil(AnvilSettings.VANILLA.withTooExpensiveCap(77).withBookCostMultiplier(0.25))
				.withLoot(LootSettings.VANILLA.with(LootCategory.FISHING, new LootSettings.Category(0.3, 2.5)))
				.with(SHARPNESS, EnchantmentSettings.of(9, 4).withConflict(MENDING, true).withTradeMaxLevel(3))
				.with(MENDING, EnchantmentSettings.of(null, null).withEnabled(false));
		String text = ConfigCodec.toShareString(config);
		check(text.startsWith(ConfigCodec.SHARE_PREFIX) && ConfigCodec.fromShareString("  " + text + "\n").equals(config),
				"share string round-trips a config (" + text.length() + " characters)");
		check(rejects("not a string"), "a string without the EC1: prefix is rejected");
		check(rejects(ConfigCodec.SHARE_PREFIX + "%%%"), "a string with invalid base64 is rejected");
		check(rejects(text.substring(0, text.length() / 2)), "a truncated string is rejected");

		JsonObject phase3 = JsonParser.parseString("{\"config_version\": 3, \"anvil\": {\"too_expensive_cap\": 60},"
				+ " \"enchantments\": {\"minecraft:sharpness\": {\"max_level\": 6}}}").getAsJsonObject();
		ConfigData migrated = ConfigCodec.fromJson(phase3, "test");
		check(migrated.anvil().tooExpensiveCap() == 60 && Integer.valueOf(6).equals(migrated.get(SHARPNESS).maxLevel())
				&& migrated.loot().equals(LootSettings.VANILLA), "an older (format 3) document goes through the migrator");
	}

	private static boolean rejects(String text) {
		try {
			ConfigCodec.fromShareString(text);
			return false;
		} catch (IllegalArgumentException e) {
			return true;
		}
	}

	private static void warnings() {
		Map<Identifier, Integer> defaults = Map.of(SHARPNESS, 5, mc("protection"), 4);
		check(warningIds(ConfigData.EMPTY, defaults).isEmpty(), "vanilla config has no balance warnings");
		check(warningIds(ConfigData.EMPTY.withNoConflicts(true), defaults).containsAll(List.of("protection_stacking", "mending_infinity")),
				"no_conflicts warns about protection stacking and Mending + Infinity");
		ConfigData unstacked = ConfigData.EMPTY.with(mc("protection"), EnchantmentSettings.of(4, 10).withConflict(mc("fire_protection"), false));
		check(warningIds(unstacked, defaults).equals(List.of("protection_stacking")), "removing a protection conflict warns about stacking");
		check(warningIds(ConfigData.EMPTY.with(mc("protection"), EnchantmentSettings.of(6, 10)), defaults).equals(List.of("protection_level")),
				"Protection above IV warns");
		check(warningIds(ConfigData.EMPTY.with(SHARPNESS, EnchantmentSettings.of(11, 10)), defaults).equals(List.of("level_inflation")),
				"a max level above twice the default warns");
		check(warningIds(ConfigData.EMPTY.with(SHARPNESS, EnchantmentSettings.of(10, 10)), defaults).isEmpty(), "exactly twice the default does not warn");
		check(warningIds(ConfigData.EMPTY.withAnvil(AnvilSettings.VANILLA.withTooExpensiveEnabled(false)), defaults).isEmpty(),
				"no Too Expensive limit alone does not warn");
		check(warningIds(ConfigData.EMPTY.withAnvil(AnvilSettings.VANILLA.withTooExpensiveEnabled(false).withPriorWorkPenaltyMultiplier(0)), defaults)
				.equals(List.of("anvil_unlimited")), "no limit plus no prior work penalty warns");
		check(warningIds(ConfigData.EMPTY.withEnchantingTable(EnchantingTableSettings.VANILLA.withLapisCost(2, 0).withLevelCost(2, 0)), defaults)
				.equals(List.of("free_table")), "a free top table slot warns");
		check(warningIds(ConfigData.EMPTY.withLoot(LootSettings.VANILLA.with(LootCategory.CHESTS, LootSettings.Category.VANILLA.withLevelMultiplier(4))), defaults)
				.equals(List.of("loot_levels.chests")), "a chest loot level multiplier above 3 warns");
		check(warningIds(ConfigData.EMPTY.withMobEquipment(MobEquipmentSettings.VANILLA.withMaxPower(60)), defaults).equals(List.of("mob_power")),
				"mob max power above 50 warns");
		check(warningIds(ConfigData.EMPTY.with(mc("quick_charge"), EnchantmentSettings.of(5, 5)), defaults).equals(List.of("quick_charge_instant")),
				"Quick Charge 5 warns that crossbows load instantly");
		check(warningIds(ConfigData.EMPTY.with(mc("quick_charge"), EnchantmentSettings.of(4, 5)), defaults).isEmpty(), "Quick Charge 4 does not warn");
		check(warningIds(ConfigData.EMPTY.with(mc("lure"), EnchantmentSettings.of(6, 2)), defaults).equals(List.of("lure_broken")),
				"Lure 6 warns that fishing breaks");
		check(warningIds(ConfigData.EMPTY.with(mc("lure"), EnchantmentSettings.of(5, 2)), defaults).isEmpty(), "Lure 5 does not warn");
	}

	private static List<String> warningIds(ConfigData config, Map<Identifier, Integer> defaults) {
		return BalanceWarnings.check(config, defaults::get).stream().map(BalanceWarnings.Warning::id).toList();
	}

	private static void builtInPresets(ClientGameTestContext context, TestDedicatedServerContext server) {
		for (BuiltInPreset preset : BuiltInPreset.values()) {
			server.runCommand("enchconfig preset apply " + preset.id());
			ConfigData expected = server.computeOnServer(s -> preset.build(DataPackDefaults.all()));
			context.waitFor(mc -> ConfigManager.get().equals(expected), 200);
			check(true, "/enchconfig preset apply " + preset.id() + " replaces the config with the preset");
		}
		// Last applied: hardcore.
		check(server.computeOnServer(s -> !ConfigManager.get().get(MENDING).enabled() && ConfigManager.get().existingItems() == ExistingItemPolicy.CLAMP
				&& ConfigManager.get().anvil().tooExpensiveCap() == 30), "hardcore disables Mending, clamps existing items and caps the anvil at 30");

		ConfigData overpowered = server.computeOnServer(s -> BuiltInPreset.OVERPOWERED.build(DataPackDefaults.all()));
		check(overpowered.noConflicts() && Integer.valueOf(7).equals(overpowered.get(SHARPNESS).maxLevel())
				&& Integer.valueOf(1).equals(overpowered.get(MENDING).maxLevel()), "overpowered: no conflicts, Sharpness VII, single-level Mending unchanged");
		ConfigData balanced = server.computeOnServer(s -> BuiltInPreset.BALANCED.build(DataPackDefaults.all()));
		check(balanced.grindstone().transferToBook() && balanced.anvil().priorWorkPenaltyMultiplier() == 0.5,
				"balanced: grindstone moves enchantments to books, prior work penalty halved");
		check(BuiltInPreset.VANILLA.build(Map.of()).equals(ConfigData.EMPTY), "vanilla with no enchantments is the empty config");
	}

	private static void savedPresets(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runCommand("enchconfig preset apply balanced");
		server.runCommand("enchconfig set anvil too_expensive_cap 77");
		server.runCommand("enchconfig preset save " + SAVED);
		check(ConfigFolder.PRESETS.exists(SAVED), "/enchconfig preset save writes " + ConfigFolder.PRESETS.path(SAVED));
		context.waitFor(mc -> ClientSyncedConfig.presets().contains(SAVED), 100);
		check(true, "the client receives the saved preset's name");

		server.runCommand("enchconfig preset save vanilla");
		check(!ConfigFolder.PRESETS.exists("vanilla"), "a saved preset cannot take a built-in name");
		server.runCommand("enchconfig preset save ../escape");
		check(!Files.exists(ConfigFolder.PRESETS.dir().resolveSibling("escape.json")), "a preset name cannot leave the presets folder");

		server.runCommand("enchconfig preset apply vanilla");
		context.waitFor(mc -> ConfigManager.get().anvil().tooExpensiveCap() == AnvilSettings.VANILLA_CAP, 200);
		server.runCommand("enchconfig preset apply " + SAVED);
		context.waitFor(mc -> ConfigManager.get().anvil().tooExpensiveCap() == 77, 200);
		check(server.computeOnServer(s -> ConfigManager.get().grindstone().transferToBook()), "applying the saved preset restores everything it held");

		server.runCommand("enchconfig preset delete " + SAVED);
		context.waitFor(mc -> !ClientSyncedConfig.presets().contains(SAVED), 100);
		check(!ConfigFolder.PRESETS.exists(SAVED), "/enchconfig preset delete removes the file and the client's list entry");
	}

	private static void exportImport(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand("enchconfig preset apply overpowered");
		server.runCommand("enchconfig set minecraft:sharpness weight 2");
		context.waitFor(mc -> ConfigManager.get().get(SHARPNESS).weight() == 2, 200);
		ConfigData state = server.computeOnServer(s -> ConfigManager.get());

		server.runCommand("enchconfig export file " + EXPORTED);
		server.runCommand("enchconfig reset all");
		context.waitFor(mc -> !ConfigManager.get().noConflicts(), 200);
		server.runCommand("enchconfig import file " + EXPORTED);
		context.waitFor(mc -> ConfigManager.get().equals(state), 200);
		check(true, "export file + import file restores the exact config");

		server.runCommand("enchconfig import string EC1:garbage");
		check(server.computeOnServer(s -> ConfigManager.get().equals(state)), "a broken import string leaves the config unchanged");

		// GUI path: the client builds the string from the synced config and sends /enchconfig import string.
		context.waitFor(mc -> ClientSyncedConfig.get().equals(state), 200);
		String text = context.computeOnClient(mc -> Sharing.currentShareString());
		server.runCommand("enchconfig reset all");
		context.waitFor(mc -> !ClientSyncedConfig.get().noConflicts(), 200);
		context.runOnClient(mc -> ConfigCommandSender.importString(text));
		connection.waitForServerboundPackets();
		context.waitFor(mc -> ConfigManager.get().equals(state), 200);
		check(true, "a share string copied in the GUI and imported restores the exact config (" + text.length() + " characters)");

		String exported = context.computeOnClient(mc -> {
			try {
				return Sharing.exportToFile();
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
		check(context.computeOnClient(mc -> {
			try {
				return ConfigCodec.fromShareString(Sharing.fileAsShareString(exported)).withDefaultEntries(ClientSyncedConfig.allDefaults()).equals(state);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}), "the GUI's file export reads back as the same config");
	}

	private static void presetsScreen(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand("enchconfig preset save " + SAVED);
		context.waitFor(mc -> ClientSyncedConfig.presets().contains(SAVED), 100);
		context.runOnClient(mc -> mc.gui.setScreen(new PresetsScreen(new TitleScreen())));
		context.waitTick();
		List<String> expectedRows = Stream.concat(BuiltInPreset.ids().stream(), Stream.of(SAVED)).toList();
		check(context.computeOnClient(mc -> ((PresetsScreen) mc.gui.screen()).rowIdsForTesting()).equals(expectedRows),
				"presets screen lists the built-in presets, then the saved one");

		check(context.computeOnClient(mc -> Sharing.warningsFor(BuiltInPreset.OVERPOWERED.build(ClientSyncedConfig.allDefaults())).stream()
				.map(BalanceWarnings.Warning::id).toList().containsAll(List.of("protection_stacking", "mending_infinity", "protection_level"))),
				"the apply confirmation previews overpowered's balance warnings");

		context.runOnClient(mc -> {
			PresetsScreen screen = (PresetsScreen) mc.gui.screen();
			screen.selectForTesting("vanilla");
			screen.applySelectedForTesting();
		});
		context.waitTick();
		check(context.computeOnClient(mc -> mc.gui.screen() instanceof ConfirmScreen), "apply asks for confirmation first");
		check(server.computeOnServer(s -> ConfigManager.get().noConflicts()), "nothing changes before confirming");
		context.runOnClient(mc -> ConfigCommandSender.applyPreset("vanilla")); // What "Yes" runs.
		connection.waitForServerboundPackets();
		context.waitFor(mc -> !ConfigManager.get().noConflicts(), 200);
		check(true, "confirming sends /enchconfig preset apply vanilla");
		// Wait for the client copy too, or the next wait could pass on the old (overpowered) copy.
		context.waitFor(mc -> !ClientSyncedConfig.get().noConflicts(), 200);

		// Warnings reach the list and global screens once the server config has some.
		server.runCommand("enchconfig set global no_conflicts true");
		context.waitFor(mc -> ClientSyncedConfig.get().noConflicts(), 200);
		List<String> clientWarnings = context.computeOnClient(mc -> Sharing.currentWarnings().stream().map(BalanceWarnings.Warning::id).toList());
		check(clientWarnings.size() == 2, "the synced config's warnings are computed on the client: " + clientWarnings);
		context.runOnClient(mc -> mc.gui.setScreen(GlobalScreenFactory.create(null)));
		context.waitTick();
		check(context.computeOnClient(mc -> allOptions((YACLScreen) mc.gui.screen()).stream()
				.anyMatch(o -> o.name().getString().equals("No conflicts ⚠") && o.description().text().getString().contains("Protection types can be combined"))),
				"the global screen marks no_conflicts and explains the warning in its tooltip");
		server.runCommand("enchconfig preset delete " + SAVED);
	}

	private static void translations(ClientGameTestContext context) {
		List<String> raw = new ArrayList<>();
		context.runOnClient(mc -> mc.gui.setScreen(GlobalScreenFactory.create(null)));
		context.waitTick();
		collectRaw(context, raw);
		context.runOnClient(mc -> {
			EnchantmentInfo info = EnchantmentInfo.load(mc.getConnection().registryAccess()).stream()
					.filter(i -> i.id().equals(SHARPNESS)).findFirst().orElseThrow();
			mc.gui.setScreen(EnchantmentScreenFactory.create(null, info));
		});
		context.waitTick();
		collectRaw(context, raw);
		check(raw.isEmpty(), "every option name and tooltip on the YACL screens is translated " + raw);

		check(context.computeOnClient(mc -> Stream.of("sword", "fishing_rod", "other", "boots")
				.allMatch(type -> !EnchantmentInfo.itemTypeName(type).getString().startsWith("enchanmentconfig."))), "item type names are translated");

		List<String> missing = context.computeOnClient(mc -> {
			ConfigData everything = ConfigData.EMPTY.withNoConflicts(true)
					.withAnvil(AnvilSettings.VANILLA.withTooExpensiveEnabled(false).withPriorWorkPenaltyMultiplier(0))
					.withEnchantingTable(EnchantingTableSettings.VANILLA.withLapisCost(2, 0).withLevelCost(2, 0))
					.withLoot(LootSettings.VANILLA.with(LootCategory.CHESTS, LootSettings.Category.VANILLA.withLevelMultiplier(4)))
					.withMobEquipment(MobEquipmentSettings.VANILLA.withMaxPower(60))
					.with(mc("protection"), EnchantmentSettings.of(9, 10));
			return BalanceWarnings.check(everything, id -> 4).stream().map(w -> (TranslatableContents) w.message().getContents())
					.map(TranslatableContents::getKey).filter(key -> !Language.getInstance().has(key)).toList();
		});
		check(missing.isEmpty(), "every balance warning has a lang entry " + missing);
	}

	private static void collectRaw(ClientGameTestContext context, List<String> raw) {
		raw.addAll(context.computeOnClient(mc -> allOptions((YACLScreen) mc.gui.screen()).stream()
				.flatMap(o -> Stream.of(o.name().getString(), o.description().text().getString()))
				.filter(text -> text.contains("enchanmentconfig."))
				.toList()));
	}

	private static void bookDescriptions(ClientGameTestContext context) {
		List<String> withDescriptions = tooltip(context, true);
		// Other mods may colour enchantment names with formatting codes, so compare the plain text.
		int sharpness = withDescriptions.stream().map(net.minecraft.ChatFormatting::stripFormatting).toList().indexOf("Sharpness III");
		check(sharpness >= 0 && withDescriptions.get(sharpness + 1).contains("Increases melee damage."),
				"an enchanted book shows Sharpness's description right under it " + withDescriptions);
		int mending = withDescriptions.indexOf("Mending");
		String mendingText = String.join(" ", withDescriptions.subList(mending + 1, withDescriptions.size())).replaceAll("\\s+", " ");
		check(mending > sharpness && mendingText.contains("Experience you collect repairs the item."), "and Mending's, wrapped onto short lines");
		List<String> without = tooltip(context, false);
		check(without.stream().noneMatch(line -> line.contains("Increases melee damage.")), "turning book descriptions off removes them " + without);
		context.runOnClient(mc -> ClientSettings.setBookDescriptions(true));
	}

	private static List<String> tooltip(ClientGameTestContext context, boolean descriptions) {
		return context.computeOnClient(mc -> {
			ClientSettings.setBookDescriptions(descriptions);
			var lookup = mc.getConnection().registryAccess();
			ItemEnchantments.Mutable stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
			Holder<Enchantment> sharp = TestSupport.enchantment(lookup, Enchantments.SHARPNESS);
			stored.set(sharp, 3);
			stored.set(TestSupport.enchantment(lookup, Enchantments.MENDING), 1);
			ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
			book.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
			return book.getTooltipLines(Item.TooltipContext.of(lookup), mc.player, TooltipFlag.NORMAL).stream().map(Component::getString).toList();
		});
	}

	private static List<Option<?>> allOptions(YACLScreen screen) {
		return screen.config.categories().stream()
				.flatMap(category -> category.groups().stream())
				.<Option<?>>flatMap(group -> group.options().stream())
				.toList();
	}

	private static void deletePresetFiles() {
		try {
			Files.deleteIfExists(ConfigFolder.PRESETS.path(SAVED));
			Files.deleteIfExists(ConfigFolder.EXPORTS.path(EXPORTED));
			for (String name : ConfigFolder.EXPORTS.names()) {
				if (name.startsWith("export-")) {
					Files.deleteIfExists(ConfigFolder.EXPORTS.path(name));
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
