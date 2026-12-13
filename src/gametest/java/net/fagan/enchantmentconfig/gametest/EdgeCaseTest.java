package net.fagan.enchantmentconfig.gametest;

import static net.fagan.enchantmentconfig.gametest.TestSupport.check;
import static net.fagan.enchantmentconfig.gametest.TestSupport.enchantment;
import static net.fagan.enchantmentconfig.gametest.TestSupport.mc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

import com.google.gson.JsonObject;

import io.netty.buffer.Unpooled;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.item.v1.EnchantingContext;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import net.fagan.enchantmentconfig.apply.ExistingItemRules;
import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.config.ExistingItemPolicy;
import net.fagan.enchantmentconfig.network.ConfigSync;
import net.fagan.enchantmentconfig.network.ConfigSyncPayload;

/**
 * Phase 8 stress and edge cases: a hand-edited file full of mistakes (with a UTF-8 BOM), entries for
 * a mod that is no longer installed, the highest allowed levels, whole-file corruption of several
 * kinds, and the config file being deleted while the server runs.
 */
public class EdgeCaseTest implements FabricClientGameTest {
	private static final Identifier REMOVED = Identifier.fromNamespaceAndPath("removedmod", "frost_bite");
	private static final Identifier REMOVED_ITEM = Identifier.fromNamespaceAndPath("removedmod", "staff");

	/** Every value here is wrong in some way, except the ones the test relies on being kept. */
	private static final String MESSY_CONFIG = """
			{
			  "config_version": 4,
			  "no_conflicts": "yes please",
			  "anvil": "cheap",
			  "enchanting_table": { "lapis_cost_1": -3, "level_cost_3": 1e12, "bookshelf_cap": "many", "mystery": 1 },
			  "existing_items": { "policy": "bogus" },
			  "enchantability": { "items": { "removedmod:staff": 20, "minecraft:stick": 9999, "Bad Id!": 3 } },
			  "loot": { "chests": { "enchant_chance": 7 } },
			  "enchantments": {
			    "minecraft:sharpness": { "max_level": 1000000000, "conflicts": { "add": ["removedmod:frost_bite", 42, "x y"] } },
			    "minecraft:smite": { "weight": -5 },
			    "minecraft:unbreaking": { "max_level": 2.5, "weight": "abc", "colour": "red" },
			    "minecraft:mending": { "supported_items": { "add": ["removedmod:staff"] }, "sources": { "loot": "no", "space": false } },
			    "Not Valid!!": { "max_level": 3 },
			    "minecraft:power": [1, 2, 3],
			    "removedmod:frost_bite": { "enabled": false, "max_level": 3, "conflicts": { "add": ["removedmod:other"] } }
			  }
			}
			""";

	@Override
	public void runTest(ClientGameTestContext context) {
		TestSupport.deleteConfigFiles();
		// Notepad on Windows saves UTF-8 with a byte order mark; that must still load.
		TestSupport.writeConfig("﻿" + MESSY_CONFIG);
		TestWorldSave save;

		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForClientboundPackets();
			save = sp.getWorldSave();

			messyFile(context, server);
			removedMod(server);
			hugeLevels(server);
			corruptFiles(server);
			syncCodec(server);
			oldVillagerTrades(server);
			deletedMidSession(context, sp, server);
		}

		// The regenerated file holds the data pack defaults, so a restart brings sharpness back to 5.
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForClientboundPackets();
			check(server.computeOnServer(s -> enchantment(s.registryAccess(), Enchantments.SHARPNESS).value().getMaxLevel()) == 5,
					"after deleting the file mid-session and restarting, sharpness is back to its data pack max level 5");
		}

		TestSupport.deleteConfigFiles();
	}

	private static void messyFile(ClientGameTestContext context, TestServerContext server) {
		check(ConfigManager.isFileWritable(), "a file with a UTF-8 BOM and bad values still loads (not rejected as malformed)");
		ConfigData config = ConfigManager.get();
		check(!config.noConflicts(), "no_conflicts with a non-boolean value falls back to false");
		check(config.anvil().tooExpensiveCap() == 40, "an anvil section that is not an object is ignored (vanilla cap 40)");
		check(config.enchantingTable().lapisCost(0) == 0, "lapis_cost_1 = -3 is clamped to 0");
		check(config.enchantingTable().levelCost(2) == 1000, "level_cost_3 = 1e12 is clamped to 1000");
		check(config.enchantingTable().bookshelfCap() == 15, "a non-numeric bookshelf_cap keeps vanilla 15");
		check(config.existingItems() == ExistingItemPolicy.LEAVE, "an unknown existing_items policy falls back to leave");
		check(Integer.valueOf(255).equals(config.enchantability().items().get(mc("stick"))), "enchantability 9999 is clamped to 255");
		check(Integer.valueOf(20).equals(config.enchantability().items().get(REMOVED_ITEM)), "enchantability for an item that is not loaded is kept");
		check(config.enchantability().items().size() == 2, "an invalid item ID in enchantability is skipped");

		EnchantmentSettings sharpness = config.get(mc("sharpness"));
		check(sharpness != null && Integer.valueOf(255).equals(sharpness.maxLevel()), "max_level 1000000000 is clamped to 255");
		check(sharpness.conflictsAdd().equals(List.of(REMOVED)), "invalid IDs in a conflict list are skipped, valid ones kept: " + sharpness.conflictsAdd());
		check(Integer.valueOf(1).equals(config.get(mc("smite")).weight()), "weight -5 is clamped to 1");
		EnchantmentSettings unbreaking = config.get(mc("unbreaking"));
		check(unbreaking.maxLevel() == null && unbreaking.weight() == null, "a fractional max_level and a text weight are ignored");
		check(config.get(mc("mending")).sources().loot(), "a non-boolean source switch is treated as allowed");
		check(config.enchantments().keySet().stream().noneMatch(id -> id.getPath().contains("valid")), "an invalid enchantment ID key is skipped");
		EnchantmentSettings power = config.get(mc("power"));
		check(power != null && power.maxLevel() == 5, "an entry that is not an object is skipped (power gets its generated default)");

		check(server.computeOnServer(s -> enchantment(s.registryAccess(), Enchantments.SHARPNESS).value().getMaxLevel()) == 255,
				"server: sharpness max_level 255 is applied to the registry");
		check(context.computeOnClient(mc -> enchantment(mc.level.registryAccess(), Enchantments.SHARPNESS).value().getMaxLevel()) == 255,
				"client: synced registry has sharpness max_level 255");
		check(context.computeOnClient(mc -> ClientSyncedConfig.get()).equals(config), "client copy of the messy config equals the server's");

		JsonObject written = TestSupport.readConfigJson();
		check(written.getAsJsonObject("enchantments").getAsJsonObject("minecraft:sharpness").get("max_level").getAsInt() == 255,
				"the regenerated file stores the clamped value");
		check(!TestSupport.readConfig().startsWith("﻿"), "the file is rewritten without the BOM");
	}

	private static void removedMod(TestServerContext server) {
		ConfigData config = ConfigManager.get();
		EnchantmentSettings removed = config.get(REMOVED);
		check(removed != null && !removed.enabled() && Integer.valueOf(3).equals(removed.maxLevel()),
				"settings for an enchantment that is not loaded are kept in memory");
		check(TestSupport.readConfigJson().getAsJsonObject("enchantments").has(REMOVED.toString()),
				"settings for an enchantment that is not loaded are kept in the file");
		check(config.disabledIds().contains(REMOVED), "the missing enchantment still counts as disabled (harmless)");
		check(!server.computeOnServer(s -> Enchantment.areCompatible(
						enchantment(s.registryAccess(), Enchantments.SHARPNESS), enchantment(s.registryAccess(), Enchantments.SMITE))),
				"a conflict entry naming a missing enchantment does not break other conflict checks");
		check(server.computeOnServer(s -> new ItemStack(Items.DIAMOND_SWORD)
						.canBeEnchantedWith(enchantment(s.registryAccess(), Enchantments.MENDING), EnchantingContext.ACCEPTABLE)),
				"a supported_items entry naming a missing item does not break supported-item checks");
		check(server.computeOnServer(s -> s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
						.get(net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT, REMOVED)).isEmpty()),
				"the configured but missing enchantment is not registered by the mod");
	}

	private static void hugeLevels(TestServerContext server) {
		server.runCommand("enchconfig set anvil too_expensive_enabled false");

		// Combining two level-254 items gives 255; two 255s stay at 255 (the configured max).
		String combined = server.computeOnServer(s -> anvil(s, 254, 254));
		check(combined.equals("255"), "anvil: sharpness 254 + 254 = 255 (got " + combined + ")");
		String capped = server.computeOnServer(s -> anvil(s, 255, 255));
		check(capped.equals("255"), "anvil: sharpness 255 + 255 stays at 255 (got " + capped + ")");

		server.runCommand("give @a minecraft:diamond_sword[minecraft:enchantments={\"minecraft:sharpness\":255}]");
		check(server.computeOnServer(s -> player(s).getInventory().contains(stack -> EnchantmentHelper.getItemEnchantmentLevel(
				enchantment(s.registryAccess(), Enchantments.SHARPNESS), stack) == 255)), "/give accepts sharpness 255");

		// Existing items far above the max are brought down, or stripped.
		check(server.computeOnServer(s -> {
			ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
			pick.enchant(enchantment(s.registryAccess(), Enchantments.EFFICIENCY), 200);
			boolean changed = ExistingItemRules.fix(pick, ExistingItemPolicy.CLAMP, Set.of());
			return changed && EnchantmentHelper.getItemEnchantmentLevel(enchantment(s.registryAccess(), Enchantments.EFFICIENCY), pick) == 5;
		}), "existing_items clamp: efficiency 200 -> 5");
		check(server.computeOnServer(s -> {
			ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
			pick.enchant(enchantment(s.registryAccess(), Enchantments.EFFICIENCY), 200);
			ExistingItemRules.fix(pick, ExistingItemPolicy.STRIP, Set.of());
			return pick.getOrDefault(net.minecraft.core.component.DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty();
		}), "existing_items strip: efficiency 200 is removed");

		// Far above vanilla's power range, every enchantment whose range lies below the power comes out at
		// its max level (PowerCap); sharpness, raised to 255, reaches 2000 on its own.
		List<String> rolled = server.computeOnServer(s -> {
			List<String> all = new java.util.ArrayList<>();
			for (int i = 0; i < 20; i++) {
				EnchantmentHelper.selectEnchantment(s.overworld().getRandom(), new ItemStack(Items.DIAMOND_SWORD), 2000,
								s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().map(h -> (Holder<Enchantment>) h))
						.forEach(e -> all.add(e.enchantment().getRegisteredName() + "=" + e.level()
								+ (e.level() == e.enchantment().value().getMaxLevel() ? "" : "(not max)")));
			}
			return all;
		});
		check(!rolled.isEmpty() && rolled.stream().allMatch(r -> !r.endsWith("(not max)") || r.startsWith("minecraft:sharpness=")),
				"power 2000 rolls enchantments, each at its max level (sharpness 255 within its own range): " + rolled.stream().distinct().limit(8).toList());
		int normal = server.computeOnServer(s -> EnchantmentHelper.selectEnchantment(s.overworld().getRandom(), new ItemStack(Items.DIAMOND_SWORD), 30,
				s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().map(h -> (Holder<Enchantment>) h)).size());
		check(normal > 0, "power 30 still rolls enchantments: " + normal);

		server.runCommand("enchconfig set anvil too_expensive_enabled true");
	}

	/** Runs the anvil on the server with two sharpness swords; returns the result's level, or "none". */
	private static String anvil(MinecraftServer s, int left, int right) {
		Holder<Enchantment> sharpness = enchantment(s.registryAccess(), Enchantments.SHARPNESS);
		AnvilMenu menu = new AnvilMenu(0, player(s).getInventory());
		menu.getSlot(0).set(MenuTestSupport.enchanted(Items.DIAMOND_SWORD, 0, sharpness, left));
		menu.getSlot(1).set(MenuTestSupport.enchanted(Items.DIAMOND_SWORD, 0, sharpness, right));
		ItemStack result = menu.getSlot(2).getItem();
		return result.isEmpty() ? "none" : String.valueOf(EnchantmentHelper.getItemEnchantmentLevel(sharpness, result));
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	/** The compressed sync codec round-trips a config, and the "too large" notice decodes as such. */
	private static void syncCodec(TestServerContext server) {
		ConfigSyncPayload sent = server.computeOnServer(s -> ConfigSyncPayload.of(ConfigManager.get()));
		ConfigSyncPayload received = roundTrip(sent);
		check(received.config() != null && received.config().equals(sent.config()) && received.defaults().equals(sent.defaults()),
				"the compressed sync packet decodes to the same config (" + ConfigSync.encodedSize(sent) + " bytes on the wire)");
		ConfigSyncPayload notice = roundTrip(ConfigSyncPayload.tooLarge());
		check(notice.isTooLarge() && notice.config() == null, "the 'too large' notice decodes as such");
	}

	/** A trade_max_level set after a villager rolled its trades still lowers them when a player trades. */
	private static void oldVillagerTrades(TestServerContext server) {
		String before = server.computeOnServer(s -> {
			Villager villager = new Villager(EntityTypes.VILLAGER, s.overworld());
			villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 30),
					MenuTestSupport.book(enchantment(s.registryAccess(), Enchantments.SHARPNESS), 5), 12, 1, 0.05f));
			OLD_TRADER[0] = villager;
			return MenuTestSupport.describe(villager.getOffers().getFirst().getResult());
		});
		server.runCommand("enchconfig set minecraft:sharpness trade_max_level 2");
		String after = server.computeOnServer(s -> {
			Villager villager = OLD_TRADER[0];
			villager.setTradingPlayer(player(s));
			villager.setTradingPlayer(null);
			return MenuTestSupport.describe(villager.getOffers().getFirst().getResult())
					+ " price " + villager.getOffers().getFirst().getBaseCostA().getCount();
		});
		check(after.contains("minecraft:sharpness=2") && after.endsWith("price 30"),
				"an existing trade (" + before + ") is lowered to trade_max_level 2 when a player trades, price kept: " + after);
		server.runCommand("enchconfig set minecraft:sharpness trade_max_level 0");
	}

	private static final Villager[] OLD_TRADER = new Villager[1];

	private static ConfigSyncPayload roundTrip(ConfigSyncPayload payload) {
		FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
		try {
			ConfigSyncPayload.CODEC.encode(buf, payload);
			return ConfigSyncPayload.CODEC.decode(buf);
		} finally {
			buf.release();
		}
	}

	private static void corruptFiles(TestServerContext server) {
		ConfigData before = ConfigManager.get();
		for (String bad : List.of("", "[1, 2, 3]", "null", "\"just a string\"", "{\"config_version\": \"abc\"}",
				"{\"config_version\": -1}", "{\"enchantments\": {", "\u0000\u0001\u0002")) {
			TestSupport.writeConfig(bad);
			server.runCommand("enchconfig reload");
			server.runCommand("enchconfig set minecraft:sharpness weight 9");
			String shown = bad.isEmpty() ? "(empty file)" : bad.replaceAll("\\p{Cntrl}", "?");
			check(ConfigManager.get().equals(before) && !ConfigManager.isFileWritable() && TestSupport.readConfig().equals(bad),
					"corrupt file " + shown + ": rejected, previous settings kept, file not overwritten");
		}
		TestSupport.writeConfig(MESSY_CONFIG);
		server.runCommand("enchconfig reload");
		check(ConfigManager.isFileWritable() && ConfigManager.get().get(REMOVED) != null, "a fixed file is accepted again by /enchconfig reload");
	}

	private static void deletedMidSession(ClientGameTestContext context, TestSingleplayerContext sp, TestServerContext server) {
		// 1. Deleted, then an edit before any reload: the edit writes the whole current snapshot back.
		int entries = ConfigManager.get().enchantments().size();
		delete();
		server.runCommand("enchconfig set minecraft:smite weight 4");
		check(Files.exists(TestSupport.configPath()), "deleted file: the next edit recreates it");
		check(TestSupport.readConfigJson().getAsJsonObject("enchantments").size() == entries,
				"the recreated file keeps every entry that was loaded (" + entries + ")");

		// 2. Deleted, then /enchconfig reload: regenerated at once with the data pack defaults.
		delete();
		server.runCommand("enchconfig reload");
		server.waitFor(s -> Files.exists(TestSupport.configPath()), 200);
		check(true, "deleted file + /enchconfig reload: the file is regenerated immediately");
		JsonObject regenerated = TestSupport.readConfigJson();
		check(regenerated.getAsJsonObject("enchantments").getAsJsonObject("minecraft:sharpness").get("max_level").getAsInt() == 5,
				"the regenerated file has the data pack default (sharpness 5), not the old 255");
		check(!regenerated.getAsJsonObject("enchantments").has(REMOVED.toString()), "the regenerated file is a clean reset (no stale entries)");
		check(ConfigManager.isFileWritable() && ConfigManager.get().enchantments().size() > 30, "the server uses the regenerated defaults");
		sp.getConnection().waitForClientboundPackets();
		context.waitFor(mc -> ClientSyncedConfig.get().equals(ConfigManager.get()), 200);
		check(true, "the client received the reset config");

		// 3. Deleted, then vanilla /reload: same.
		delete();
		server.runCommand("reload");
		server.waitFor(s -> Files.exists(TestSupport.configPath()), 600);
		check(true, "deleted file + /reload: the file is regenerated");
	}

	private static void delete() {
		try {
			Files.delete(TestSupport.configPath());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
