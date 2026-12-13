package net.fagan.enchantmentconfig.gametest;

import static net.fagan.enchantmentconfig.gametest.MenuTestSupport.START_LEVELS;
import static net.fagan.enchantmentconfig.gametest.MenuTestSupport.checkSame;
import static net.fagan.enchantmentconfig.gametest.MenuTestSupport.describe;
import static net.fagan.enchantmentconfig.gametest.MenuTestSupport.enchanted;
import static net.fagan.enchantmentconfig.gametest.MenuTestSupport.holder;
import static net.fagan.enchantmentconfig.gametest.TestSupport.check;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EnchantingTableBlock;

import net.fagan.enchantmentconfig.apply.EnchantingTableRules;
import net.fagan.enchantmentconfig.client.ClientEnchantPreview;
import net.fagan.enchantmentconfig.network.EnchantPreviewPayload;

/**
 * Phase 4 against a dedicated server: enchanting table costs, bookshelves, enchantment count and the
 * full-roll preview, enchantability overrides, and the existing-item policy. Button clicks go
 * through real packets from the client.
 */
public class EnchantingTableMultiplayerTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		TestSupport.deleteConfigFiles();
		// Enchantability is applied when data packs load, so set the first values before the server starts.
		TestSupport.writeConfig("{\"config_version\": 3, \"enchantability\": {"
				+ "\"materials\": {\"minecraft:iron_tool_materials\": 0},"
				+ "\"items\": {\"minecraft:shield\": 12, \"minecraft:iron_pickaxe\": 20}}}");

		try (TestDedicatedServerContext server = context.worldBuilder().createServer();
				TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForClientboundPackets();
			server.runCommand("op " + server.computeOnServer(s -> connection.getServerPlayer().nameAndId().name()));
			Table t = new Table(context, server, connection, buildTable(server, connection));

			enchantability(context, t);
			bookshelves(t);
			costs(context, t);
			count(t);
			preview(context, t);
			existingItems(context, t);
		}

		TestSupport.deleteConfigFiles();
	}

	// --- enchantability ---

	private static void enchantability(ClientGameTestContext context, Table t) {
		checkSame("shield (not enchantable in vanilla) gets item value", 12, t.server.computeOnServer(s -> enchantability(Items.SHIELD)));
		checkSame("iron sword: material iron_tool_materials = 0 removes enchantability", -1, t.server.computeOnServer(s -> enchantability(Items.IRON_SWORD)));
		checkSame("iron pickaxe: item value wins over its material", 20, t.server.computeOnServer(s -> enchantability(Items.IRON_PICKAXE)));
		checkSame("diamond sword is untouched", 10, t.server.computeOnServer(s -> enchantability(Items.DIAMOND_SWORD)));

		t.set("enchconfig set enchantability item minecraft:diamond_sword 30");
		context.waitFor(mc -> enchantability(Items.DIAMOND_SWORD) == 30, 400);
		check(true, "enchantability command applies with the data-pack reload (diamond sword 30)");
		t.set("enchconfig reset enchantability item minecraft:diamond_sword");
		context.waitFor(mc -> enchantability(Items.DIAMOND_SWORD) == 10, 400);
		check(true, "enchantability reset restores the vanilla value (diamond sword 10)");

		t.open();
		int[] costs = t.fill(new ItemStack(Items.SHIELD), 64);
		check(costs[0] > 0, "a shield can be enchanted at the table: costs " + Arrays.toString(costs));
		costs = t.fill(new ItemStack(Items.IRON_SWORD), 64);
		check(costs[0] == 0 && costs[1] == 0 && costs[2] == 0, "a non-enchantable iron sword gets no offers: costs " + Arrays.toString(costs));
	}

	// --- bookshelves (32 around the table) ---

	private static void bookshelves(Table t) {
		t.open();
		int[] costs = t.fill(new ItemStack(Items.DIAMOND_SWORD), 64);
		checkSame("vanilla: bookshelves capped at 15, bottom slot costs 30", 30, costs[2]);
		t.checkClientCosts("vanilla bookshelves", costs);

		t.set("enchconfig set enchanting_table bookshelf_cap 30");
		costs = t.fill(new ItemStack(Items.DIAMOND_SWORD), 64);
		checkSame("bookshelf_cap 30: bottom slot costs 60", 60, costs[2]);
		t.checkClientCosts("bookshelf_cap 30", costs);

		t.set("enchconfig set enchanting_table bookshelf_multiplier 0.5");
		costs = t.fill(new ItemStack(Items.DIAMOND_SWORD), 64);
		checkSame("bookshelf_multiplier 0.5: 16 bookshelves, bottom slot costs 32", 32, costs[2]);

		t.set("enchconfig set enchanting_table bookshelf_multiplier 0");
		costs = t.fill(new ItemStack(Items.DIAMOND_SWORD), 64);
		check(costs[2] <= 8, "bookshelf_multiplier 0: no bookshelves count, bottom slot costs " + costs[2]);

		t.set("enchconfig set enchanting_table bookshelf_multiplier 1");
		t.set("enchconfig set enchanting_table bookshelf_cap 15");
	}

	// --- lapis and level costs ---

	private static void costs(ClientGameTestContext context, Table t) {
		t.set("enchconfig set enchanting_table lapis_cost_1 5");
		t.set("enchconfig set enchanting_table level_cost_1 7");
		checkSame("client follows the synced lapis cost", 5, context.computeOnClient(mc -> EnchantingTableRules.lapisCost(0)));
		checkSame("client: top slot needs at least the 7 levels it charges", 7, context.computeOnClient(mc -> EnchantingTableRules.requiredLevel(0, 2)));

		t.open();
		t.fill(new ItemStack(Items.DIAMOND_SWORD), 64);
		t.click(0);
		checkSame("top slot charged 7 levels", 7, START_LEVELS - MenuTestSupport.levels(t.server, t.connection));
		checkSame("top slot used 5 lapis", 64 - 5, t.lapisLeft());
		check(t.enchantmentsOnItem().size() >= 1, "top slot enchanted the sword: " + t.enchantmentsOnItem());

		t.set("enchconfig set enchanting_table lapis_cost_2 0");
		t.open();
		t.fill(new ItemStack(Items.DIAMOND_SWORD), 0);
		t.click(1);
		checkSame("middle slot with lapis_cost 0 works without lapis and charges vanilla 2 levels", 2, START_LEVELS - MenuTestSupport.levels(t.server, t.connection));
		check(t.enchantmentsOnItem().size() >= 1, "middle slot enchanted the sword without lapis: " + t.enchantmentsOnItem());

		t.set("enchconfig set enchanting_table lapis_cost_1 1");
		t.set("enchconfig set enchanting_table level_cost_1 1");
		t.set("enchconfig set enchanting_table lapis_cost_2 2");
	}

	// --- enchantment count ---

	private static void count(Table t) {
		t.set("enchconfig set enchanting_table max_enchantments 1");
		t.open();
		t.fill(new ItemStack(Items.DIAMOND_SWORD), 64);
		t.click(2);
		checkSame("max_enchantments 1: one enchantment", 1, t.enchantmentsOnItem().size());

		t.set("enchconfig set enchanting_table max_enchantments 0");
		t.set("enchconfig set enchanting_table min_enchantments 3");
		t.open();
		t.fill(new ItemStack(Items.DIAMOND_SWORD), 64);
		t.click(2);
		check(t.enchantmentsOnItem().size() >= 3, "min_enchantments 3: at least three enchantments: " + t.enchantmentsOnItem());
	}

	// --- show all enchantments (min_enchantments 3 still on) ---

	private static void preview(ClientGameTestContext context, Table t) {
		t.open();
		t.fill(new ItemStack(Items.DIAMOND_SWORD), 64);
		check(context.computeOnClient(mc -> ClientEnchantPreview.forSlot(mc.player.containerMenu.containerId, 2)) == null,
				"no preview is sent while show_all_enchantments is off");

		t.set("enchconfig set enchanting_table show_all_enchantments true");
		t.open();
		t.fill(new ItemStack(Items.DIAMOND_SWORD), 64);
		Map<String, Integer> preview = context.computeOnClient(mc -> {
			List<EnchantPreviewPayload.Entry> entries = ClientEnchantPreview.forSlot(mc.player.containerMenu.containerId, 2);
			Map<String, Integer> map = new TreeMap<>();
			if (entries != null) {
				entries.forEach(e -> map.put(e.enchantment().toString(), e.level()));
			}
			return map;
		});
		check(preview.size() >= 3, "client received the full roll of the bottom slot: " + preview);
		t.click(2);
		checkSame("the preview is exactly what the slot gave", preview, t.enchantmentsOnItem());
		t.set("enchconfig set enchanting_table show_all_enchantments false");
		t.set("enchconfig set enchanting_table min_enchantments 1");
	}

	// --- existing items ---

	private static void existingItems(ClientGameTestContext context, Table t) {
		t.server.runOnServer(s -> connection(t).closeContainer());
		t.give(0, s -> enchanted(Items.DIAMOND_SWORD, 0, holder(s, Enchantments.SHARPNESS), 10));
		context.waitTicks(45);
		checkSame("policy leave: sharpness 10 is untouched", "1x minecraft:diamond_sword{minecraft:sharpness=10} repair_cost=0", t.inventory(0));

		t.set("enchconfig set existing_items policy clamp");
		context.waitTicks(45);
		checkSame("policy clamp: sharpness 10 lowered to 5", "1x minecraft:diamond_sword{minecraft:sharpness=5} repair_cost=0", t.inventory(0));
		t.give(1, s -> MenuTestSupport.book(holder(s, Enchantments.SHARPNESS), 9));
		context.waitTicks(45);
		checkSame("policy clamp: a book's stored sharpness 9 lowered to 5", "1x minecraft:enchanted_book{minecraft:sharpness=5} repair_cost=0", t.inventory(1));

		t.set("enchconfig set existing_items policy strip");
		t.give(0, s -> enchanted(Items.DIAMOND_SWORD, 0, holder(s, Enchantments.SHARPNESS), 10, holder(s, Enchantments.UNBREAKING), 3));
		context.waitTicks(45);
		checkSame("policy strip: sharpness 10 removed, unbreaking 3 kept", "1x minecraft:diamond_sword{minecraft:unbreaking=3} repair_cost=0", t.inventory(0));

		t.set("enchconfig set existing_items policy clamp");
		t.set("enchconfig set minecraft:knockback enabled false");
		context.waitTicks(20);
		t.give(0, s -> enchanted(Items.DIAMOND_SWORD, 0, holder(s, Enchantments.KNOCKBACK), 2, holder(s, Enchantments.UNBREAKING), 3));
		context.waitTicks(45);
		checkSame("policy clamp: disabled knockback removed", "1x minecraft:diamond_sword{minecraft:unbreaking=3} repair_cost=0", t.inventory(0));
		t.set("enchconfig set minecraft:knockback enabled true");

		t.server.runOnServer(s -> connection(t).setGameMode(GameType.CREATIVE));
		t.give(0, s -> enchanted(Items.DIAMOND_SWORD, 0, holder(s, Enchantments.SHARPNESS), 10));
		context.waitTicks(45);
		checkSame("creative players are exempt", "1x minecraft:diamond_sword{minecraft:sharpness=10} repair_cost=0", t.inventory(0));
		t.server.runOnServer(s -> connection(t).setGameMode(GameType.SURVIVAL));
		context.waitTicks(45);
		checkSame("back in survival the item is clamped", "1x minecraft:diamond_sword{minecraft:sharpness=5} repair_cost=0", t.inventory(0));
		t.set("enchconfig set existing_items policy leave");
	}

	// --- helpers ---

	private static ServerPlayer connection(Table t) {
		return t.connection.getServerPlayer();
	}

	private static int enchantability(Item item) {
		Enchantable enchantable = item.components().get(DataComponents.ENCHANTABLE);
		return enchantable == null ? -1 : enchantable.value();
	}

	/** An enchanting table in a cleared 5x5x2 room with all 32 bookshelf positions filled. */
	private static BlockPos buildTable(TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		return server.computeOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			BlockPos table = player.blockPosition().east(5);
			for (BlockPos pos : BlockPos.betweenClosed(table.offset(-2, 0, -2), table.offset(2, 1, 2))) {
				player.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			}
			for (BlockPos pos : BlockPos.betweenClosed(table.offset(-2, -1, -2), table.offset(2, -1, 2))) {
				player.level().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			}
			player.level().setBlockAndUpdate(table, Blocks.ENCHANTING_TABLE.defaultBlockState());
			for (BlockPos offset : EnchantingTableBlock.BOOKSHELF_OFFSETS) {
				player.level().setBlockAndUpdate(table.offset(offset), Blocks.BOOKSHELF.defaultBlockState());
			}
			return table;
		});
	}

	/** One enchanting table next to the test player, driven from both sides. */
	private record Table(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, BlockPos pos) {
		void set(String command) {
			MenuTestSupport.setAndSync(context, server, connection, command);
		}

		/** Opens the table with a fresh XP pool and an empty inventory. */
		void open() {
			MenuTestSupport.open(server, connection, (id, inventory, player) -> new EnchantmentMenu(id, inventory, ContainerLevelAccess.create(player.level(), pos)));
			context.waitForScreen(EnchantmentScreen.class);
		}

		/** Puts {@code item} and {@code lapis} lapis into the table on the server; returns the costs it rolled. */
		int[] fill(ItemStack item, int lapis) {
			int[] costs = server.computeOnServer(s -> {
				EnchantmentMenu menu = menu();
				menu.getSlot(0).set(ItemStack.EMPTY);
				menu.getSlot(1).set(lapis > 0 ? new ItemStack(Items.LAPIS_LAZULI, lapis) : ItemStack.EMPTY);
				menu.getSlot(0).set(item);
				menu.broadcastChanges();
				return menu.costs.clone();
			});
			connection.waitForClientboundPackets();
			return costs;
		}

		void checkClientCosts(String label, int[] serverCosts) {
			int[] client = context.computeOnClient(mc -> ((EnchantmentMenu) mc.player.containerMenu).costs.clone());
			checkSame(label + " / client shows the server's costs", Arrays.toString(serverCosts), Arrays.toString(client));
		}

		/** Clicks a slot's button from the client, as the screen does. */
		void click(int slot) {
			context.runOnClient(mc -> mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId, slot));
			connection.waitForServerboundPackets();
			connection.waitForClientboundPackets();
		}

		int lapisLeft() {
			return server.computeOnServer(s -> menu().getSlot(1).getItem().getCount());
		}

		Map<String, Integer> enchantmentsOnItem() {
			return server.computeOnServer(s -> {
				Map<String, Integer> map = new TreeMap<>();
				for (Object2IntMap.Entry<Holder<Enchantment>> entry : EnchantmentHelper.getEnchantmentsForCrafting(menu().getSlot(0).getItem()).entrySet()) {
					map.put(entry.getKey().getRegisteredName(), entry.getIntValue());
				}
				return map;
			});
		}

		void give(int slot, Function<MinecraftServer, ItemStack> stack) {
			server.runOnServer(s -> connection.getServerPlayer().getInventory().setItem(slot, stack.apply(s)));
		}

		String inventory(int slot) {
			return server.computeOnServer(s -> describe(connection.getServerPlayer().getInventory().getItem(slot)));
		}

		private EnchantmentMenu menu() {
			return (EnchantmentMenu) connection.getServerPlayer().containerMenu;
		}
	}
}
