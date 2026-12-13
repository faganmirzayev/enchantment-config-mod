package net.fagan.enchantmentconfig.client;

import java.util.List;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.network.EnchantPreviewPayload;

/**
 * The latest enchanting table preview the server sent ({@code show_all_enchantments}). It belongs to
 * one menu; the screen only shows it while that menu is open and the slot still has a cost.
 */
public final class ClientEnchantPreview {
	private static volatile @Nullable EnchantPreviewPayload latest;

	private ClientEnchantPreview() { }

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(EnchantPreviewPayload.TYPE, (payload, context) -> latest = payload);
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> latest = null);
	}

	/** The enchantments the slot (0..2) of menu {@code containerId} will give, or null if unknown. */
	public static @Nullable List<EnchantPreviewPayload.Entry> forSlot(int containerId, int slot) {
		EnchantPreviewPayload payload = latest;
		return payload != null && payload.containerId() == containerId ? payload.slots().get(slot) : null;
	}
}
