package net.fagan.enchantmentconfig.network;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

import net.fagan.enchantmentconfig.config.EnchantingTableSettings;

/** Sends {@link EnchantPreviewPayload}s for the {@code show_all_enchantments} option. */
public final class EnchantPreview {
	private EnchantPreview() { }

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(EnchantPreviewPayload.TYPE, EnchantPreviewPayload.CODEC);
	}

	/**
	 * Sends the full roll of each slot to {@code player}, if their client has the mod.
	 *
	 * @param rollOfSlot the slot's enchantments, or an empty list for an empty slot
	 */
	public static void send(ServerPlayer player, int containerId, IntFunction<List<EnchantmentInstance>> rollOfSlot) {
		if (!ServerPlayNetworking.canSend(player, EnchantPreviewPayload.TYPE)) {
			return;
		}

		List<List<EnchantPreviewPayload.Entry>> slots = new ArrayList<>();
		for (int slot = 0; slot < EnchantingTableSettings.SLOTS; slot++) {
			List<EnchantPreviewPayload.Entry> entries = new ArrayList<>();
			for (EnchantmentInstance instance : rollOfSlot.apply(slot)) {
				instance.enchantment().unwrapKey().ifPresent(key -> entries.add(new EnchantPreviewPayload.Entry(key.identifier(), instance.level())));
			}
			slots.add(entries);
		}
		ServerPlayNetworking.send(player, new EnchantPreviewPayload(containerId, slots));
	}
}
