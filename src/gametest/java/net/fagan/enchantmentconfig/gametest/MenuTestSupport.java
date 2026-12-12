package net.fagan.enchantmentconfig.gametest;

import static net.fagan.enchantmentconfig.gametest.TestSupport.check;

import java.util.Map;
import java.util.TreeMap;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuConstructor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;

import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.config.ConfigManager;

/**
 * Helpers for driving container menus against the in-process dedicated server: the server opens the
 * menu and fills it, the client recomputes on its own, and the result is taken with a real click packet.
 */
final class MenuTestSupport {
	static final int START_LEVELS = 1000;

	private MenuTestSupport() { }

	/** Runs an op command on the server and waits until the client's synced copy has caught up. */
	static void setAndSync(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, String command) {
		server.runCommand(command);
		connection.waitForClientboundPackets();
		context.waitFor(mc -> ClientSyncedConfig.get().equals(ConfigManager.get()), 200);
	}

	/** Places {@code block} next to the player and returns its position. */
	static BlockPos placeNextTo(TestDedicatedServerContext server, TestDedicatedServerConnection connection, Block block, int offset) {
		return server.computeOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			BlockPos pos = player.blockPosition().east(offset);
			player.level().setBlockAndUpdate(pos, block.defaultBlockState());
			return pos;
		});
	}

	/** Gives the player a fresh XP pool and an empty inventory, then opens the menu from {@code constructor}. */
	static void open(TestDedicatedServerContext server, TestDedicatedServerConnection connection, MenuConstructor constructor) {
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			player.closeContainer();
			player.getInventory().clearContent();
			player.setExperienceLevels(START_LEVELS);
			player.openMenu(new SimpleMenuProvider(constructor, Component.literal("test")));
		});
	}

	/** Shift-clicks the result slot (slot 2 in both the anvil and the grindstone) from the client. */
	static void takeResultFromClient(ClientGameTestContext context, TestDedicatedServerConnection connection) {
		context.runOnClient(mc -> mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId, 2, 0, ContainerInput.QUICK_MOVE, mc.player));
		connection.waitForServerboundPackets();
		connection.waitForClientboundPackets();
	}

	static int levels(TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		return server.computeOnServer(s -> connection.getServerPlayer().experienceLevel);
	}

	static Holder<Enchantment> holder(MinecraftServer server, ResourceKey<Enchantment> key) {
		return TestSupport.enchantment(server.registryAccess(), key);
	}

	static ItemStack enchanted(Item item, int repairCost, Object... enchantmentsAndLevels) {
		ItemStack stack = new ItemStack(item);
		for (int i = 0; i < enchantmentsAndLevels.length; i += 2) {
			@SuppressWarnings("unchecked")
			Holder<Enchantment> enchantment = (Holder<Enchantment>) enchantmentsAndLevels[i];
			stack.enchant(enchantment, (Integer) enchantmentsAndLevels[i + 1]);
		}
		stack.set(DataComponents.REPAIR_COST, repairCost);
		return stack;
	}

	static ItemStack book(Holder<Enchantment> enchantment, int level) {
		return enchanted(Items.ENCHANTED_BOOK, 0, enchantment, level);
	}

	/**
	 * A side-independent description of a stack: server and client stacks hold different registry
	 * objects, so they are compared by IDs, levels, count and repair cost instead of by equality.
	 */
	static String describe(ItemStack stack) {
		if (stack.isEmpty()) {
			return "empty";
		}
		Map<String, Integer> enchantments = new TreeMap<>();
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
			enchantments.put(entry.getKey().getRegisteredName(), entry.getIntValue());
		}
		return stack.getCount() + "x " + stack.typeHolder().getRegisteredName() + enchantments + " repair_cost=" + stack.getOrDefault(DataComponents.REPAIR_COST, 0);
	}

	static void checkSame(String what, Object server, Object client) {
		check(server.equals(client), what + ": server " + server + " == client " + client);
	}
}
