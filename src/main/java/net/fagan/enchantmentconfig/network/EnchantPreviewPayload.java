package net.fagan.enchantmentconfig.network;

import java.util.ArrayList;
import java.util.List;

import io.netty.handler.codec.DecoderException;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.config.EnchantingTableSettings;

/**
 * Server-to-client list of every enchantment each enchanting table slot will give, for the
 * {@code show_all_enchantments} option. Vanilla only syncs one clue per slot; the full roll is only
 * known to the server, because the client never rolls. Only sent while the option is on, and only to
 * clients that have the mod.
 *
 * @param containerId the menu the preview belongs to, so a stale preview is never shown on another menu
 * @param slots       for each of the 3 slots, its enchantments in roll order (empty if the slot is empty)
 */
public record EnchantPreviewPayload(int containerId, List<List<Entry>> slots) implements CustomPacketPayload {
	public static final Type<EnchantPreviewPayload> TYPE = new Type<>(EnchantmentConfig.id("enchant_preview"));
	/** More than any roll can hold; bounds what a bad packet can make the client allocate. */
	private static final int MAX_PER_SLOT = 256;
	public static final StreamCodec<FriendlyByteBuf, EnchantPreviewPayload> CODEC = StreamCodec.of(EnchantPreviewPayload::write, EnchantPreviewPayload::read);

	/** One enchantment of a roll. */
	public record Entry(Identifier enchantment, int level) { }

	public EnchantPreviewPayload {
		if (slots.size() != EnchantingTableSettings.SLOTS) {
			throw new IllegalArgumentException("a preview needs exactly " + EnchantingTableSettings.SLOTS + " slots");
		}
		slots = slots.stream().map(List::copyOf).toList();
	}

	@Override
	public Type<EnchantPreviewPayload> type() {
		return TYPE;
	}

	private static void write(FriendlyByteBuf buf, EnchantPreviewPayload payload) {
		buf.writeVarInt(payload.containerId);
		for (List<Entry> slot : payload.slots) {
			buf.writeVarInt(slot.size());
			for (Entry entry : slot) {
				buf.writeIdentifier(entry.enchantment);
				buf.writeVarInt(entry.level);
			}
		}
	}

	private static EnchantPreviewPayload read(FriendlyByteBuf buf) {
		int containerId = buf.readVarInt();
		List<List<Entry>> slots = new ArrayList<>();
		for (int i = 0; i < EnchantingTableSettings.SLOTS; i++) {
			int size = buf.readVarInt();
			if (size < 0 || size > MAX_PER_SLOT) {
				throw new DecoderException("Enchantment Config preview: " + size + " enchantments in one slot");
			}
			List<Entry> slot = new ArrayList<>(size);
			for (int j = 0; j < size; j++) {
				slot.add(new Entry(buf.readIdentifier(), buf.readVarInt()));
			}
			slots.add(slot);
		}
		return new EnchantPreviewPayload(containerId, slots);
	}
}
