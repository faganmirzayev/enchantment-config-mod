package net.fagan.enchantmentconfig.client.gui;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.config.BalanceWarnings;
import net.fagan.enchantmentconfig.config.ConfigData;

/**
 * The confirmation before a preset or import replaces the whole server config. It lists the balance
 * warnings the new config would raise, when the client can know them in advance.
 */
final class ReplaceConfirmScreen {
	private ReplaceConfirmScreen() { }

	/** @param preview the config that would be applied, or null if only the server knows it (a saved preset) */
	static Screen create(Screen back, Component title, @Nullable ConfigData preview, Runnable onConfirm) {
		MutableComponent message = GuiText.t("replace.message");
		if (preview == null) {
			message.append("\n\n").append(GuiText.t("replace.server_checks").withStyle(ChatFormatting.GRAY));
		} else {
			List<BalanceWarnings.Warning> warnings = Sharing.warningsFor(preview);
			if (!warnings.isEmpty()) {
				message.append("\n\n").append(GuiText.t("warnings.count", warnings.size()).withStyle(ChatFormatting.GOLD));
				warnings.forEach(w -> message.append("\n").append(Component.literal("- ").append(w.message()).withStyle(ChatFormatting.GOLD)));
			}
		}
		return new ConfirmScreen(confirmed -> {
			if (confirmed) {
				onConfirm.run();
			}
			Minecraft.getInstance().gui.setScreen(back);
		}, title, message);
	}
}
