package net.fagan.enchantmentconfig.client.gui;

import java.io.IOException;
import java.nio.file.Files;

import com.mojang.blaze3d.Blaze3D;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.config.ConfigCodec;
import net.fagan.enchantmentconfig.preset.ConfigFolder;

/**
 * Picks a config file from this client's {@code config/enchanmentconfig/exports} folder and sends it
 * to the server as an import. Files can be dropped into that folder by hand ("Open folder").
 */
final class FileImportScreen extends Screen {
	private final Screen parent;
	private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 33, 33);
	private @Nullable NamedEntryList list;
	private @Nullable Button importButton;

	FileImportScreen(Screen parent) {
		super(GuiText.t("files.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		layout.addTitleHeader(title, font);
		list = layout.addToContents(new NamedEntryList(minecraft, width, layout, this::updateButtons));
		list.show(ConfigFolder.EXPORTS.names().stream()
				.map(name -> new NamedEntryList.Row(name, Component.literal(name + ".json"), Component.literal(ConfigFolder.EXPORTS.dir().toString())))
				.toList());

		LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
		importButton = footer.addChild(Button.builder(GuiText.t("files.import"), b -> importSelected()).width(100).build());
		footer.addChild(Button.builder(GuiText.t("files.open_folder"), b -> openFolder()).width(100).build());
		footer.addChild(Button.builder(CommonComponents.GUI_BACK, b -> onClose()).width(100).build());

		layout.visitWidgets(this::addRenderableWidget);
		updateButtons();
		repositionElements();
	}

	@Override
	protected void repositionElements() {
		layout.arrangeElements();
		if (list != null) {
			list.updateSize(width, layout);
		}
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	private void updateButtons() {
		if (importButton != null) {
			importButton.active = list != null && list.selectedRow() != null && ConfigCommandSender.canEdit();
		}
	}

	private void openFolder() {
		try {
			Files.createDirectories(ConfigFolder.EXPORTS.dir());
		} catch (IOException e) {
			PresetsScreen.toast(GuiText.t("presets.import_failed"), Component.literal(String.valueOf(e.getMessage())));
			return;
		}
		Blaze3D.openPath(ConfigFolder.EXPORTS.dir());
	}

	private void importSelected() {
		NamedEntryList.Row row = list == null ? null : list.selectedRow();
		if (row == null) {
			return;
		}
		try {
			String shareString = Sharing.fileAsShareString(row.id());
			PresetsScreen.confirmImport(this, shareString, ConfigCodec.fromShareString(shareString));
		} catch (IOException | IllegalArgumentException e) {
			PresetsScreen.toast(GuiText.t("presets.import_failed"), Component.literal(String.valueOf(e.getMessage())));
		}
	}
}
