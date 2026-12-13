package net.fagan.enchantmentconfig.gametest;

import static net.fagan.enchantmentconfig.gametest.MenuTestSupport.START_LEVELS;
import static net.fagan.enchantmentconfig.gametest.MenuTestSupport.book;
import static net.fagan.enchantmentconfig.gametest.MenuTestSupport.checkSame;
import static net.fagan.enchantmentconfig.gametest.MenuTestSupport.describe;
import static net.fagan.enchantmentconfig.gametest.MenuTestSupport.enchanted;
import static net.fagan.enchantmentconfig.gametest.MenuTestSupport.holder;
import static net.fagan.enchantmentconfig.gametest.TestSupport.check;

import java.util.function.Function;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.apply.AnvilRules;
import net.fagan.enchantmentconfig.client.ClientSyncedConfig;

/**
 * Anvil rules against a dedicated server. For every case it checks that three numbers agree: the
 * server's cost, the cost the client displays (synced), and the cost the client computes on its own
 * from its synced config. When the result is taken through a real click packet, it also checks that
 * exactly that many levels were charged.
 */
public class AnvilMultiplayerTest implements FabricClientGameTest {
	private static final String SWORD = "1x minecraft:diamond_sword";

	/** What the server computed; {@code name} is the rename typed into the screen, if any. */
	private record ServerSide(int cost, String result, @Nullable String name) { }

	private record ClientSide(int shownCost, int computedCost, String computedResult) { }

	@Override
	public void runTest(ClientGameTestContext context) {
		TestSupport.deleteConfigFiles();
		// Raise sharpness to 7 before the server builds its registry, to test combining past vanilla's 5.
		TestSupport.writeConfig("{\"config_version\": 2, \"enchantments\": {\"minecraft:sharpness\": {\"max_level\": 7}}}");

		try (TestDedicatedServerContext server = context.worldBuilder().createServer();
				TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForClientboundPackets();
			check(context.computeOnClient(mc -> ClientSyncedConfig.status()) == ClientSyncedConfig.Status.RECEIVED, "client received the config");
			server.runCommand("op " + server.computeOnServer(s -> connection.getServerPlayer().nameAndId().name()));
			BlockPos anvil = MenuTestSupport.placeNextTo(server, connection, Blocks.ANVIL, 2);
			int fee = server.computeOnServer(s -> holder(s, Enchantments.SHARPNESS).value().getAnvilCost());
			int bookFee = Math.max(1, fee / 2);
			Anvil a = new Anvil(context, server, connection, anvil);

			// --- vanilla defaults ---
			a.expect("vanilla: sharpness IV + IV book", a.swordAndBook(4, 0, 4), bookFee * 5, SWORD + "{minecraft:sharpness=5} repair_cost=1");
			a.takeAndCheckCharged(bookFee * 5, SWORD + "{minecraft:sharpness=5} repair_cost=1");

			// --- same-level upgrade off ---
			a.set("enchconfig set anvil same_level_upgrade false");
			a.expect("same_level_upgrade=false: IV + IV stays IV", a.swordAndBook(4, 0, 4), bookFee * 4, SWORD + "{minecraft:sharpness=4} repair_cost=1");
			a.set("enchconfig set anvil same_level_upgrade true");

			// --- cost multipliers ---
			a.set("enchconfig set anvil book_cost_multiplier 3");
			a.expect("book_cost_multiplier=3", a.swordAndBook(4, 0, 4), bookFee * 5 * 3, SWORD + "{minecraft:sharpness=5} repair_cost=1");
			a.takeAndCheckCharged(bookFee * 5 * 3, SWORD + "{minecraft:sharpness=5} repair_cost=1");
			a.set("enchconfig set anvil book_cost_multiplier 1");

			a.set("enchconfig set anvil item_cost_multiplier 2");
			ServerSide items = a.run(s -> sword(s, 4, 0), s -> sword(s, 4, 0), null);
			a.expect("item_cost_multiplier=2: sword + sword", items, fee * 5 * 2, SWORD + "{minecraft:sharpness=5} repair_cost=1");
			a.set("enchconfig set anvil item_cost_multiplier 1");

			// --- prior work penalty ---
			a.expect("prior work penalty vanilla (repair_cost 31)", a.swordAndBook(4, 31, 4), 31 + bookFee * 5, SWORD + "{minecraft:sharpness=5} repair_cost=63");
			a.set("enchconfig set anvil prior_work_penalty_multiplier 0.5");
			a.expect("prior_work_penalty_multiplier=0.5", a.swordAndBook(4, 31, 4), 16 + bookFee * 5, SWORD + "{minecraft:sharpness=5} repair_cost=63");
			a.set("enchconfig set anvil prior_work_penalty_multiplier 0");
			a.expect("prior_work_penalty_multiplier=0 (disabled)", a.swordAndBook(4, 31, 4), bookFee * 5, SWORD + "{minecraft:sharpness=5} repair_cost=63");
			a.takeAndCheckCharged(bookFee * 5, SWORD + "{minecraft:sharpness=5} repair_cost=63");
			a.set("enchconfig set anvil prior_work_penalty_multiplier 1");

			// --- "Too Expensive!" cap ---
			int expensive = 39 + bookFee * 5;
			a.expect("vanilla cap 40: cost " + expensive + " is too expensive", a.swordAndBook(4, 39, 4), expensive, "empty");
			a.screenshot("anvil-1-vanilla-cap-too-expensive");
			a.set("enchconfig set anvil too_expensive_cap 100");
			a.expect("cap 100: cost " + expensive + " is allowed", a.swordAndBook(4, 39, 4), expensive, SWORD + "{minecraft:sharpness=5} repair_cost=79");
			a.screenshot("anvil-2-cap-100-shows-cost");
			a.takeAndCheckCharged(expensive, SWORD + "{minecraft:sharpness=5} repair_cost=79");
			a.set("enchconfig set anvil too_expensive_cap 10");
			a.expect("cap 10: cost " + (7 + bookFee * 5) + " is too expensive", a.swordAndBook(4, 7, 4), 7 + bookFee * 5, "empty");
			a.screenshot("anvil-3-cap-10-too-expensive");
			ServerSide rename = a.run(s -> enchanted(Items.DIAMOND_SWORD, 20), s -> ItemStack.EMPTY, "Renamed");
			a.expect("cap 10: rename-only price is held at cap - 1", rename, 9, SWORD + "{} repair_cost=20");
			a.set("enchconfig set anvil too_expensive_enabled false");
			a.expect("cap disabled: cost " + expensive + " is allowed", a.swordAndBook(4, 39, 4), expensive, SWORD + "{minecraft:sharpness=5} repair_cost=79");
			a.screenshot("anvil-4-cap-disabled-shows-cost");
			a.takeAndCheckCharged(expensive, SWORD + "{minecraft:sharpness=5} repair_cost=79");
			// Vanilla blocks enchanting a stack by pricing it at the cap. No vanilla item is both stackable and
			// enchantable, so build one: sticks with an enchantments component, made a sharpness target.
			a.set("enchconfig set minecraft:sharpness supported_items_add minecraft:stick");
			ServerSide stack = a.run(AnvilMultiplayerTest::twoEnchantableSticks, s -> book(holder(s, Enchantments.SHARPNESS), 4), null);
			a.expect("cap disabled: a stack of two items still cannot be enchanted", stack, AnvilRules.DISABLED_CAP, "empty");
			a.set("enchconfig set minecraft:sharpness supported_items_remove minecraft:stick");
			a.set("enchconfig set anvil too_expensive_enabled true");
			a.set("enchconfig set anvil too_expensive_cap 40");

			// --- past the vanilla max level, up to the configured max_level 7 ---
			check(context.computeOnClient(mc -> TestSupport.enchantment(mc.level.registryAccess(), Enchantments.SHARPNESS).value().getMaxLevel()) == 7,
					"client registry has sharpness max_level 7");
			a.expect("max_level 7: VI + VI book -> VII", a.swordAndBook(6, 0, 6), bookFee * 7, SWORD + "{minecraft:sharpness=7} repair_cost=1");
			a.takeAndCheckCharged(bookFee * 7, SWORD + "{minecraft:sharpness=7} repair_cost=1");
			a.expect("max_level 7: VII + VII book stays VII", a.swordAndBook(7, 0, 7), bookFee * 7, SWORD + "{minecraft:sharpness=7} repair_cost=1");
		}

		TestSupport.deleteConfigFiles();
	}

	private static ItemStack twoEnchantableSticks(MinecraftServer server) {
		ItemStack sticks = new ItemStack(Items.STICK, 2);
		sticks.set(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
		return sticks;
	}

	private static ItemStack sword(MinecraftServer server, int sharpness, int repairCost) {
		return enchanted(Items.DIAMOND_SWORD, repairCost, holder(server, Enchantments.SHARPNESS), sharpness);
	}

	/** One anvil next to the test player, driven from both sides. */
	private record Anvil(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, BlockPos pos) {
		void set(String command) {
			MenuTestSupport.setAndSync(context, server, connection, command);
		}

		ServerSide swordAndBook(int swordLevel, int repairCost, int bookLevel) {
			return run(s -> sword(s, swordLevel, repairCost), s -> book(holder(s, Enchantments.SHARPNESS), bookLevel), null);
		}

		/** Opens the anvil, fills it on the server, and returns what the server computed. */
		ServerSide run(Function<MinecraftServer, ItemStack> left, Function<MinecraftServer, ItemStack> right, @Nullable String name) {
			// Taking a result can damage and finally break a real anvil (vanilla's 12% chance per use),
			// which would close the menu at once; put a fresh one back before every run.
			server.runOnServer(s -> connection.getServerPlayer().level().setBlockAndUpdate(pos, Blocks.ANVIL.defaultBlockState()));
			MenuTestSupport.open(server, connection, (id, inventory, player) -> new AnvilMenu(id, inventory, ContainerLevelAccess.create(player.level(), pos)));
			context.waitForScreen(AnvilScreen.class);
			ServerSide result = server.computeOnServer(s -> {
				AnvilMenu menu = (AnvilMenu) connection.getServerPlayer().containerMenu;
				menu.getSlot(0).set(left.apply(s));
				menu.getSlot(1).set(right.apply(s));
				if (name != null) {
					menu.setItemName(name);
				}
				menu.broadcastChanges();
				return new ServerSide(menu.getCost(), describe(menu.getSlot(2).getItem()), name);
			});
			connection.waitForClientboundPackets();
			return result;
		}

		/** Checks the server, the client's display and the client's own computation all agree with the expectation. */
		void expect(String label, ServerSide server, int expectedCost, String expectedResult) {
			ClientSide client = context.computeOnClient(mc -> {
				AnvilMenu menu = (AnvilMenu) mc.player.containerMenu;
				int shown = menu.getCost();
				if (server.name() != null) {
					// As the anvil screen does: set the name on the client menu, then send it to the server.
					menu.setItemName(server.name());
				}
				menu.createResult(); // the client's own computation, from its synced config
				return new ClientSide(shown, menu.getCost(), describe(menu.getSlot(2).getItem()));
			});
			checkSame(label + " / displayed cost", server.cost(), client.shownCost());
			checkSame(label + " / client-computed cost", server.cost(), client.computedCost());
			checkSame(label + " / client-computed result", server.result(), client.computedResult());
			checkSame(label + " / expected cost", expectedCost, server.cost());
			checkSame(label + " / expected result", expectedResult, server.result());
		}

		void takeAndCheckCharged(int cost, String expectedItem) {
			MenuTestSupport.takeResultFromClient(context, connection);
			checkSame("levels charged after taking the result", cost, START_LEVELS - MenuTestSupport.levels(server, connection));
			String taken = server.computeOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
					if (!stack.isEmpty()) {
						return describe(stack);
					}
				}
				return "nothing";
			});
			checkSame("item received", expectedItem, taken);
		}

		void screenshot(String name) {
			context.waitTicks(3);
			context.takeScreenshot(name);
		}
	}
}
