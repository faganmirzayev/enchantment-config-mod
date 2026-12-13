package net.fagan.enchantmentconfig.gametest;

import static net.fagan.enchantmentconfig.gametest.TestSupport.check;
import static net.fagan.enchantmentconfig.gametest.TestSupport.enchantment;

import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.item.v1.EnchantingContext;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.apply.ExistingItemRules;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.ExistingItemPolicy;
import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.network.ConfigSync;
import net.fagan.enchantmentconfig.network.ConfigSyncPayload;

/**
 * Phase 8 performance check. Times the hot paths the mod adds (anvil result, conflict and
 * supported-item queries, the once-a-second existing-item scan, the config sync packet) with the
 * generated default config and with a worst-case config: 4096 entries, and conflict and item
 * lists of 1024 IDs on every real enchantment. Times are logged; the limits are generous, so the
 * test only fails on a real regression, not on a slow machine.
 */
public class PerformanceTest implements FabricClientGameTest {
	private static final int LIST = 1024;

	@Override
	public void runTest(ClientGameTestContext context) {
		TestSupport.deleteConfigFiles();
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForClientboundPackets();

			Timings vanilla = server.computeOnServer(PerformanceTest::measure);
			log("default config", vanilla);

			List<String> realIds = server.computeOnServer(s -> s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElementIds()
					.map(key -> key.identifier().toString()).toList());
			TestSupport.writeConfig(worstCase(realIds).toString());
			server.runCommand("enchconfig reload");
			server.waitFor(s -> ConfigManager.get().enchantments().size() == 4096, 600);
			sp.getConnection().waitForClientboundPackets();
			Timings heavy = server.computeOnServer(PerformanceTest::measure);
			log("worst-case config", heavy);

			check(heavy.anvilNs < 1_000_000, "anvil result with the worst-case config takes under 1 ms (" + micros(heavy.anvilNs) + " µs)");
			check(heavy.compatibleNs < 50_000, "a conflict check takes under 50 µs (" + micros(heavy.compatibleNs) + " µs)");
			check(heavy.supportedNs < 50_000, "a supported-item check takes under 50 µs (" + micros(heavy.supportedNs) + " µs)");
			check(heavy.scanNs < 2_000_000, "the once-a-second scan of a full inventory takes under 2 ms (" + micros(heavy.scanNs) + " µs)");
			if (heavy.payloadBytes <= ConfigSyncPayload.MAX_SIZE) {
				context.waitFor(mc -> ClientSyncedConfig.get().equals(ConfigManager.get()), 600);
				check(true, "the worst-case sync packet (" + heavy.payloadBytes + " bytes) fits the limit and reaches the client");
			} else {
				// Too big for one packet (many enchantment mods): it must be skipped, not kill the connection.
				context.waitTicks(40);
				context.waitFor(mc -> ClientSyncedConfig.status() == ClientSyncedConfig.Status.TOO_LARGE, 200);
				check(server.computeOnServer(s -> s.getPlayerList().getPlayers().size()) == 1 && context.computeOnClient(mc -> mc.getConnection() != null),
						"an oversized sync packet (" + heavy.payloadBytes + " bytes) is replaced by the 'too large' notice and the player stays connected");
			}
			check(heavy.encodeNs < 500_000_000L, "encoding the worst-case sync packet takes under 0.5 s (" + heavy.encodeNs / 1_000_000 + " ms); it is sent only on changes and joins");

			// A config that stays too large even compressed (random IDs barely compress): clients get the
			// "too large" notice, drop their copy and stay connected, while the server keeps the config.
			TestSupport.writeConfig(incompressible().toString());
			server.runCommand("enchconfig reload");
			server.waitFor(s -> ConfigManager.get().enchantments().containsKey(net.minecraft.resources.Identifier.parse("perfmod:random_" + (INCOMPRESSIBLE_ENTRIES - 1))), 600);
			context.waitFor(mc -> ClientSyncedConfig.status() == ClientSyncedConfig.Status.TOO_LARGE, 600);
			check(server.computeOnServer(s -> s.getPlayerList().getPlayers().size()) == 1 && context.computeOnClient(mc -> mc.getConnection() != null)
							&& context.computeOnClient(mc -> ClientSyncedConfig.get().enchantments().isEmpty()),
					"a config still too large after compression sends the 'too large' notice: the client drops its old copy and stays connected");
			TestSupport.writeConfig(worstCase(realIds).toString());
			server.runCommand("enchconfig reload");
			server.waitFor(s -> ConfigManager.get().enchantments().size() == 4096, 600);
			context.waitFor(mc -> ClientSyncedConfig.status() == ClientSyncedConfig.Status.RECEIVED, 600);

			// The tick with policy clamp and a player holding 36 enchanted items: the scan runs on one tick in 20.
			server.runOnServer(PerformanceTest::fillInventory);
			server.runCommand("enchconfig set existing_items policy clamp");
			server.runCommand("gamemode survival @a");
			context.waitTicks(100);
			long avgTick = server.computeOnServer(MinecraftServer::getAverageTickTimeNanos);
			EnchantmentConfig.LOGGER.info("[gametest] perf: average server tick {} µs over the last 100 ticks with policy clamp", micros(avgTick));
			check(avgTick < 50_000_000L, "the server stays under the 50 ms tick budget with the scan running (" + micros(avgTick) + " µs average)");
		}
		TestSupport.deleteConfigFiles();
	}

	private record Timings(long anvilNs, long compatibleNs, long supportedNs, long scanNs, int payloadBytes, long encodeNs) { }

	private static Timings measure(MinecraftServer s) {
		Holder<Enchantment> sharpness = enchantment(s.registryAccess(), Enchantments.SHARPNESS);
		Holder<Enchantment> unbreaking = enchantment(s.registryAccess(), Enchantments.UNBREAKING);
		ServerPlayer player = s.getPlayerList().getPlayers().getFirst();

		AnvilMenu menu = new AnvilMenu(0, player.getInventory());
		ItemStack sword = MenuTestSupport.enchanted(Items.DIAMOND_SWORD, 0, sharpness, 4);
		ItemStack book = MenuTestSupport.book(sharpness, 4);
		menu.getSlot(0).set(sword.copy());
		long anvil = average(20_000, () -> {
			long start = System.nanoTime();
			menu.getSlot(1).set(book.copy()); // recomputes the result
			return System.nanoTime() - start;
		});

		long compatible = average(200_000, () -> {
			long start = System.nanoTime();
			Enchantment.areCompatible(sharpness, unbreaking);
			return System.nanoTime() - start;
		});

		ItemStack stick = new ItemStack(Items.STICK);
		long supported = average(200_000, () -> {
			long start = System.nanoTime();
			stick.canBeEnchantedWith(sharpness, EnchantingContext.ACCEPTABLE);
			return System.nanoTime() - start;
		});

		fillInventory(s);
		Set<net.minecraft.resources.Identifier> disabled = ConfigManager.get().disabledIds();
		long scan = average(2_000, () -> {
			long start = System.nanoTime();
			ExistingItemRules.scan(player, ExistingItemPolicy.CLAMP, disabled);
			return System.nanoTime() - start;
		});

		long encodeStart = System.nanoTime();
		int bytes = ConfigSync.encodedSize(ConfigSyncPayload.of(ConfigManager.get()));
		long encode = System.nanoTime() - encodeStart;
		return new Timings(anvil, compatible, supported, scan, bytes, encode);
	}

	/** Fills the main inventory with swords carrying three enchantments each, all within their max level. */
	private static void fillInventory(MinecraftServer s) {
		ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
		for (int i = 0; i < 36; i++) {
			player.getInventory().setItem(i, MenuTestSupport.enchanted(Items.DIAMOND_SWORD, 0,
					enchantment(s.registryAccess(), Enchantments.SHARPNESS), 5,
					enchantment(s.registryAccess(), Enchantments.UNBREAKING), 3,
					enchantment(s.registryAccess(), Enchantments.LOOTING), 3));
		}
	}

	/** Runs {@code op} after a warm-up and returns its average time in nanoseconds. */
	private static long average(int runs, LongSupplier op) {
		for (int i = 0; i < runs / 4; i++) {
			op.getAsLong();
		}
		long total = 0;
		for (int i = 0; i < runs; i++) {
			total += op.getAsLong();
		}
		return total / runs;
	}

	/** 4096 entries; every real enchantment also gets 1024 extra conflicts and 1024 extra items. */
	private static JsonObject worstCase(List<String> realIds) {
		JsonObject root = new JsonObject();
		root.addProperty("config_version", 4);
		JsonObject enchantments = new JsonObject();
		JsonArray fakeEnchantments = new JsonArray();
		JsonArray fakeItems = new JsonArray();
		for (int i = 0; i < LIST; i++) {
			fakeEnchantments.add("perfmod:enchantment_" + i);
			fakeItems.add("perfmod:item_" + i);
		}
		for (String id : realIds) {
			JsonObject entry = new JsonObject();
			entry.add("conflicts", addList(fakeEnchantments));
			entry.add("supported_items", addList(fakeItems));
			enchantments.add(id, entry);
		}
		for (int i = 0; enchantments.size() < 4096; i++) {
			JsonObject entry = new JsonObject();
			entry.addProperty("max_level", 3);
			enchantments.add("perfmod:filler_" + i, entry);
		}
		root.add("enchantments", enchantments);
		return root;
	}

	private static final int INCOMPRESSIBLE_ENTRIES = 256;

	/** 256 entries with 1024 random 64-character item IDs each: about 18 MB of sync data that gzip cannot shrink below 8 MiB. */
	private static JsonObject incompressible() {
		java.util.Random random = new java.util.Random(42);
		String alphabet = "abcdefghijklmnopqrstuvwxyz0123456789_";
		JsonObject enchantments = new JsonObject();
		for (int i = 0; i < INCOMPRESSIBLE_ENTRIES; i++) {
			JsonArray items = new JsonArray();
			for (int j = 0; j < LIST; j++) {
				StringBuilder path = new StringBuilder(64);
				for (int k = 0; k < 64; k++) {
					path.append(alphabet.charAt(random.nextInt(alphabet.length())));
				}
				items.add("perfmod:" + path);
			}
			JsonObject entry = new JsonObject();
			entry.add("supported_items", addList(items));
			enchantments.add("perfmod:random_" + i, entry);
		}
		JsonObject root = new JsonObject();
		root.addProperty("config_version", 4);
		root.add("enchantments", enchantments);
		return root;
	}

	private static JsonObject addList(JsonArray ids) {
		JsonObject object = new JsonObject();
		object.add("add", ids.deepCopy());
		return object;
	}

	private static void log(String label, Timings t) {
		EnchantmentConfig.LOGGER.info("[gametest] perf ({}): anvil result {} µs, conflict check {} ns, supported-item check {} ns, inventory scan {} µs, sync packet {} KiB encoded in {} ms",
				label, micros(t.anvilNs), t.compatibleNs, t.supportedNs, micros(t.scanNs), t.payloadBytes / 1024, t.encodeNs / 1_000_000);
	}

	private static String micros(long nanos) {
		return String.format(java.util.Locale.ROOT, "%.1f", nanos / 1000.0);
	}
}
