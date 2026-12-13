package net.fagan.enchantmentconfig.apply;

import java.util.Iterator;
import java.util.Set;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.ExistingItemPolicy;

/**
 * Applies the {@code existing_items} policy to items players already have.
 *
 * <p>Once a second the server checks every player who is not in creative mode: their inventory
 * (including armor and offhand), the item on their cursor, and the menu they have open, such as a
 * chest, so items are fixed as soon as a player touches them. Unopened containers and items on the
 * ground are not scanned; they are fixed once a player carries them. Both {@code enchantments} and
 * the {@code stored_enchantments} of enchanted books are checked. A changed stack is synced to the
 * client by the menu's normal change tracking.
 */
public final class ExistingItemRules {
	/** Ticks between scans: one second. */
	public static final int INTERVAL = 20;

	private ExistingItemRules() { }

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ExistingItemRules::tick);
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % INTERVAL != 0) {
			return;
		}
		ConfigData config = ConfigManager.get();
		if (config.existingItems() == ExistingItemPolicy.LEAVE) {
			return;
		}
		Set<Identifier> disabled = config.disabledIds();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!player.isCreative()) {
				scan(player, config.existingItems(), disabled);
			}
		}
	}

	/** Fixes every item the player can reach right now. Returns the number of stacks changed. */
	public static int scan(ServerPlayer player, ExistingItemPolicy policy, Set<Identifier> disabled) {
		int changed = 0;
		Inventory inventory = player.getInventory();
		changed += scan(inventory, policy, disabled);
		AbstractContainerMenu menu = player.containerMenu;
		if (menu != player.inventoryMenu) {
			for (Slot slot : menu.slots) {
				// The player's own inventory slots were just checked.
				if (slot.container != inventory && fix(slot.getItem(), policy, disabled)) {
					slot.setChanged();
					changed++;
				}
			}
		}
		if (fix(menu.getCarried(), policy, disabled)) {
			changed++;
		}
		return changed;
	}

	private static int scan(Container container, ExistingItemPolicy policy, Set<Identifier> disabled) {
		int changed = 0;
		for (int i = 0; i < container.getContainerSize(); i++) {
			if (fix(container.getItem(i), policy, disabled)) {
				changed++;
			}
		}
		if (changed > 0) {
			container.setChanged();
		}
		return changed;
	}

	/**
	 * Applies the policy to the items villagers sell, in place. An enchanted book left without any
	 * enchantment is no longer worth selling, so that trade is removed. Returns the number of offers
	 * changed or removed.
	 */
	public static int fixOffers(MerchantOffers offers) {
		ConfigData config = ConfigManager.get();
		if (config.existingItems() == ExistingItemPolicy.LEAVE) {
			return 0;
		}
		Set<Identifier> disabled = config.disabledIds();
		int changed = 0;
		Iterator<MerchantOffer> iterator = offers.iterator();
		while (iterator.hasNext()) {
			ItemStack result = iterator.next().getResult();
			if (fix(result, config.existingItems(), disabled)) {
				changed++;
				ItemEnchantments stored = result.get(DataComponents.STORED_ENCHANTMENTS);
				if (result.is(Items.ENCHANTED_BOOK) && (stored == null || stored.isEmpty())) {
					iterator.remove();
				}
			}
		}
		return changed;
	}

	/** Applies the policy to one stack in place. Returns whether it changed. */
	public static boolean fix(ItemStack stack, ExistingItemPolicy policy, Set<Identifier> disabled) {
		if (stack.isEmpty() || policy == ExistingItemPolicy.LEAVE) {
			return false;
		}
		boolean enchantments = fix(stack, DataComponents.ENCHANTMENTS, policy, disabled);
		boolean stored = fix(stack, DataComponents.STORED_ENCHANTMENTS, policy, disabled);
		return enchantments || stored;
	}

	private static boolean fix(ItemStack stack, DataComponentType<ItemEnchantments> type, ExistingItemPolicy policy, Set<Identifier> disabled) {
		ItemEnchantments current = stack.get(type);
		if (current == null || current.isEmpty()) {
			return false;
		}

		ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(current);
		boolean changed = false;
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : current.entrySet()) {
			Holder<Enchantment> enchantment = entry.getKey();
			int level = entry.getIntValue();
			int max = enchantment.value().getMaxLevel();
			boolean isDisabled = enchantment.unwrapKey().map(key -> disabled.contains(key.identifier())).orElse(false);
			if (isDisabled || (level > max && policy == ExistingItemPolicy.STRIP)) {
				mutable.set(enchantment, 0);
				changed = true;
			} else if (level > max) {
				mutable.set(enchantment, max);
				changed = true;
			}
		}

		if (changed) {
			stack.set(type, mutable.toImmutable());
		}
		return changed;
	}
}
