package net.fagan.enchantmentconfig.client.gui;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

/** A selectable list of named rows with a title and a grey detail line, for presets and files. */
final class NamedEntryList extends ObjectSelectionList<NamedEntryList.Entry> {
	private static final int ROW_HEIGHT = 24;

	/** One row; {@code id} is what the screen acts on. */
	record Row(String id, Component title, Component detail) { }

	private final Runnable onSelect;

	NamedEntryList(Minecraft minecraft, int width, HeaderAndFooterLayout layout, Runnable onSelect) {
		super(minecraft, width, layout.getContentHeight(), layout.getHeaderHeight(), ROW_HEIGHT);
		this.onSelect = onSelect;
	}

	void show(List<Row> rows) {
		replaceEntries(rows.stream().map(Entry::new).toList());
		refreshScrollAmount();
	}

	@Nullable Row selectedRow() {
		Entry selected = getSelected();
		return selected == null ? null : selected.row;
	}

	void select(String id) {
		children().stream().filter(entry -> entry.row.id().equals(id)).findFirst().ifPresent(this::setSelected);
	}

	@Override
	public void setSelected(@Nullable Entry selected) {
		super.setSelected(selected);
		onSelect.run();
	}

	@Override
	public int getRowWidth() {
		return Math.min(340, width - 20);
	}

	final class Entry extends ObjectSelectionList.Entry<Entry> {
		private final Row row;

		Entry(Row row) {
			this.row = row;
		}

		Row row() {
			return row;
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
			graphics.text(minecraft.font, row.title(), getContentX(), getContentY() + 1, 0xFFFFFFFF);
			graphics.text(minecraft.font, row.detail(), getContentX(), getContentY() + 12, 0xFF808080);
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (!event.isLeftMouse()) {
				return false;
			}
			setSelected(this);
			return true;
		}

		@Override
		public Component getNarration() {
			return row.title();
		}
	}
}
