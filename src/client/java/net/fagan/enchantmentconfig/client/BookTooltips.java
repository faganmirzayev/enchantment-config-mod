package net.fagan.enchantmentconfig.client;

import java.util.ArrayList;
import java.util.List;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * Adds a short description under each enchantment of an enchanted book, from the lang key
 * {@code enchantment.<namespace>.<path>.desc} (the convention other description mods use too, so
 * modded enchantments that ship such keys are covered). Enchantments without a key get nothing.
 * Switched off with the client setting {@link ClientSettings#bookDescriptions()}.
 */
public final class BookTooltips {
	/** Tooltip lines are not wrapped by the game, so long descriptions are split at this width. */
	private static final int MAX_WIDTH = 200;
	private static final String INDENT = "  ";

	private BookTooltips() { }

	static void register() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (ClientSettings.bookDescriptions()) {
				addDescriptions(stack, lines);
			}
		});
	}

	/** Inserts the descriptions; public for the client gametest. */
	public static void addDescriptions(ItemStack stack, List<Component> lines) {
		ItemEnchantments stored = stack.get(DataComponents.STORED_ENCHANTMENTS);
		if (stored == null || stored.isEmpty()) {
			return;
		}

		for (Object2IntMap.Entry<Holder<Enchantment>> entry : stored.entrySet()) {
			Holder<Enchantment> enchantment = entry.getKey();
			String key = descriptionKey(enchantment);
			if (key == null || !Language.getInstance().has(key)) {
				continue;
			}
			// Right under the enchantment's own line when it is there (it is unless another mod rewrote it).
			int nameLine = lines.indexOf(Enchantment.getFullname(enchantment, entry.getIntValue()));
			int at = nameLine >= 0 ? nameLine + 1 : lines.size();
			lines.addAll(at, wrap(Component.translatable(key)));
		}
	}

	private static String descriptionKey(Holder<Enchantment> enchantment) {
		return enchantment.unwrapKey()
				.map(key -> {
					Identifier id = key.identifier();
					return "enchantment." + id.getNamespace() + "." + id.getPath() + ".desc";
				})
				.orElse(null);
	}

	private static List<Component> wrap(Component text) {
		List<Component> wrapped = new ArrayList<>();
		Style style = Style.EMPTY.withColor(ChatFormatting.DARK_GRAY);
		for (FormattedText line : Minecraft.getInstance().font.getSplitter().splitLines(text, MAX_WIDTH, Style.EMPTY)) {
			wrapped.add(Component.literal(INDENT + line.getString(Integer.MAX_VALUE)).withStyle(style));
		}
		return wrapped;
	}
}
