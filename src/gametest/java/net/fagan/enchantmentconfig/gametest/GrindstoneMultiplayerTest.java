package net.fagan.enchantmentconfig.gametest;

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

import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import net.fagan.enchantmentconfig.mixin.GrindstoneMenuAccessor;

/**
 * Grindstone rules against a dedicated server: XP refund scaling and "transfer to book", with the
 * client's own result computation checked against the server's.
 */
public class GrindstoneMultiplayerTest implements FabricClientGameTest {
	private static final String SWORD = "1x minecraft:diamond_sword";

	@Override
	public void runTest(ClientGameTestContext context) {
		TestSupport.deleteConfigFiles();

		try (TestDedicatedServerContext server = context.worldBuilder().createServer();
				TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForClientboundPackets();
			server.runCommand("op " + server.computeOnServer(s -> connection.getServerPlayer().nameAndId().name()));
			Grindstone g = new Grindstone(context, server, connection, MenuTestSupport.placeNextTo(server, connection, Blocks.GRINDSTONE, 2));
			// Vanilla XP for grinding sharpness V + unbreaking III: a random value in [half, 2 * half - 1].
			int half = server.computeOnServer(s -> (int) Math.ceil((holder(s, Enchantments.SHARPNESS).value().getMinCost(5)
					+ holder(s, Enchantments.UNBREAKING).value().getMinCost(3)) / 2.0));

			// --- XP refund ---
			g.fill(GrindstoneMultiplayerTest::enchantedSword, s -> ItemStack.EMPTY);
			g.checkResult("vanilla grind", SWORD + "{minecraft:vanishing_curse=1} repair_cost=1");
			int xp = g.takeAndMeasureXp();
			check(xp >= half && xp <= 2 * half - 1, "vanilla XP refund " + xp + " is within " + half + ".." + (2 * half - 1));

			g.set("enchconfig set grindstone xp_refund_multiplier 3");
			g.fill(GrindstoneMultiplayerTest::enchantedSword, s -> ItemStack.EMPTY);
			xp = g.takeAndMeasureXp();
			check(xp >= Math.round(half * 3.0) && xp <= Math.round((2 * half - 1) * 3.0), "xp_refund_multiplier=3: refund " + xp + " is 3x the vanilla range");

			g.set("enchconfig set grindstone xp_refund_multiplier 0");
			g.fill(GrindstoneMultiplayerTest::enchantedSword, s -> ItemStack.EMPTY);
			checkSame("xp_refund_multiplier=0: no XP", 0, g.takeAndMeasureXp());
			g.set("enchconfig set grindstone xp_refund_multiplier 1");

			// --- transfer to book: off (vanilla) ---
			g.fill(GrindstoneMultiplayerTest::enchantedSword, s -> ItemStack.EMPTY);
			checkSame("transfer off: input slot refuses a plain book (server)", false, g.serverMayPlaceBook());
			checkSame("transfer off: input slot refuses a plain book (client)", false, g.clientMayPlaceBook());
			g.fill(GrindstoneMultiplayerTest::enchantedSword, s -> new ItemStack(Items.BOOK));
			g.checkResult("transfer off: sword + book has no result", "empty");

			// --- transfer to book: on ---
			g.set("enchconfig set grindstone transfer_to_book true");
			checkSame("transfer on: input slot accepts a plain book (server)", true, g.serverMayPlaceBook());
			checkSame("transfer on: input slot accepts a plain book (client)", true, g.clientMayPlaceBook());
			String book = "1x minecraft:enchanted_book{minecraft:sharpness=5, minecraft:unbreaking=3} repair_cost=0";
			g.fill(s -> new ItemStack(Items.BOOK), GrindstoneMultiplayerTest::enchantedSword);
			g.checkResult("transfer on: book in the first slot works too", book);
			g.fill(GrindstoneMultiplayerTest::enchantedSword, s -> new ItemStack(Items.BOOK, 3));
			g.checkResult("transfer on: sword + 3 books -> enchanted book without the curse", book);
			checkSame("transfer: no XP", 0, g.takeAndMeasureXp());
			String received = server.computeOnServer(s -> describe(connection.getServerPlayer().getInventory().getNonEquipmentItems().stream()
					.filter(stack -> !stack.isEmpty()).findFirst().orElse(ItemStack.EMPTY)));
			checkSame("transfer: player received the enchanted book", book, received);
			checkSame("transfer: sword stays, keeping only its curse", SWORD + "{minecraft:vanishing_curse=1} repair_cost=1", g.serverSlot(0));
			checkSame("transfer: one book used up", "2x minecraft:book{} repair_cost=0", g.serverSlot(1));
			checkSame("transfer: client sees the same sword", g.serverSlot(0), g.clientSlot(0));
			checkSame("transfer: client sees the same books", g.serverSlot(1), g.clientSlot(1));
		}

		TestSupport.deleteConfigFiles();
	}

	private static ItemStack enchantedSword(MinecraftServer server) {
		return enchanted(Items.DIAMOND_SWORD, 0, holder(server, Enchantments.SHARPNESS), 5,
				holder(server, Enchantments.UNBREAKING), 3, holder(server, Enchantments.VANISHING_CURSE), 1);
	}

	/** One grindstone next to the test player, driven from both sides. */
	private record Grindstone(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, BlockPos pos) {
		void set(String command) {
			MenuTestSupport.setAndSync(context, server, connection, command);
		}

		void fill(Function<MinecraftServer, ItemStack> top, Function<MinecraftServer, ItemStack> bottom) {
			MenuTestSupport.open(server, connection, (id, inventory, player) -> new GrindstoneMenu(id, inventory, ContainerLevelAccess.create(player.level(), pos)));
			context.waitForScreen(GrindstoneScreen.class);
			server.runOnServer(s -> {
				GrindstoneMenu menu = (GrindstoneMenu) connection.getServerPlayer().containerMenu;
				menu.getSlot(0).set(top.apply(s));
				menu.getSlot(1).set(bottom.apply(s));
				menu.broadcastChanges();
			});
			connection.waitForClientboundPackets();
		}

		void checkResult(String label, String expected) {
			String serverResult = server.computeOnServer(s -> describe(connection.getServerPlayer().containerMenu.getSlot(2).getItem()));
			String clientResult = context.computeOnClient(mc -> {
				GrindstoneMenu menu = (GrindstoneMenu) mc.player.containerMenu;
				Container inputs = ((GrindstoneMenuAccessor) menu).enchanmentconfig$getRepairSlots();
				menu.slotsChanged(inputs); // the client's own computation, from its synced config
				return describe(menu.getSlot(2).getItem());
			});
			checkSame(label + " / client-computed result", serverResult, clientResult);
			checkSame(label + " / expected result", expected, serverResult);
		}

		boolean serverMayPlaceBook() {
			return server.computeOnServer(s -> connection.getServerPlayer().containerMenu.getSlot(1).mayPlace(new ItemStack(Items.BOOK)));
		}

		boolean clientMayPlaceBook() {
			return context.computeOnClient(mc -> mc.player.containerMenu.getSlot(1).mayPlace(new ItemStack(Items.BOOK)));
		}

		String serverSlot(int slot) {
			return server.computeOnServer(s -> describe(connection.getServerPlayer().containerMenu.getSlot(slot).getItem()));
		}

		String clientSlot(int slot) {
			return context.computeOnClient(mc -> describe(mc.player.containerMenu.getSlot(slot).getItem()));
		}

		/** Takes the result from the client; returns XP points gained, counting orbs not yet picked up. */
		int takeAndMeasureXp() {
			server.runCommand("kill @e[type=minecraft:experience_orb]");
			int before = server.computeOnServer(s -> connection.getServerPlayer().totalExperience);
			MenuTestSupport.takeResultFromClient(context, connection);
			return server.computeOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				int orbs = player.level().getEntitiesOfClass(ExperienceOrb.class, new AABB(pos).inflate(16)).stream().mapToInt(ExperienceOrb::getValue).sum();
				return orbs + player.totalExperience - before;
			});
		}
	}
}
