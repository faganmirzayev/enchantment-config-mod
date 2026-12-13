package net.fagan.enchantmentconfig.client.gui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Draws list-row text cut to a width with an ellipsis, and shows the full text as a tooltip. */
final class RowText {
	private static final String ELLIPSIS = "…";
	/** Tooltip lines are not wrapped by the game, so long ones are split at this width. */
	private static final int TOOLTIP_WIDTH = 250;

	private RowText() { }

	/** Draws {@code text} at most {@code maxWidth} wide; returns whether it had to be cut. */
	static boolean draw(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int maxWidth, int color) {
		if (font.width(text) <= maxWidth) {
			graphics.text(font, text, x, y, color);
			return false;
		}
		Style style = text.getStyle();
		FormattedText cut = font.substrByWidth(text, Math.max(0, maxWidth - font.width(ELLIPSIS)));
		FormattedCharSequence shown = FormattedCharSequence.composite(
				Language.getInstance().getVisualOrder(cut), FormattedCharSequence.forward(ELLIPSIS, style));
		graphics.text(font, shown, x, y, color);
		return true;
	}

	/** Shows {@code lines} as a wrapped tooltip at the mouse. */
	static void tooltip(GuiGraphicsExtractor graphics, Font font, List<Component> lines) {
		Minecraft minecraft = Minecraft.getInstance();
		int mouseX = (int) minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
		int mouseY = (int) minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
		List<FormattedCharSequence> wrapped = new ArrayList<>();
		for (Component line : lines) {
			wrapped.addAll(font.split(line, TOOLTIP_WIDTH));
		}
		graphics.setTooltipForNextFrame(font, wrapped, mouseX, mouseY);
	}
}
