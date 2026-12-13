package net.fagan.enchantmentconfig.client.gui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.config.ConfigCodec;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.preset.BuiltInPreset;
import net.fagan.enchantmentconfig.preset.ConfigFolder;

/**
 * Presets and sharing: apply a built-in or saved preset, save the current settings as a preset,
 * copy or paste a share string, and export or import a file in this client's config folder.
 * Everything that changes the server is an {@code /enchconfig} command; copying and exporting only
 * read the synced config, so they also work for players who may not edit.
 */
public class PresetsScreen extends Screen {
	private static final int BUTTON_WIDTH = 76;

	private final Screen parent;
	private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 33, 56);
	private @Nullable NamedEntryList list;
	private @Nullable EditBox nameBox;
	private @Nullable Button apply;
	private @Nullable Button delete;
	private @Nullable Button save;
	private final Runnable onSync = this::rebuildList;

	public PresetsScreen(Screen parent) {
		super(GuiText.t("presets.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		layout.addTitleHeader(title, font);
		list = layout.addToContents(new NamedEntryList(minecraft, width, layout, this::updateButtons));

		LinearLayout footer = layout.addToFooter(LinearLayout.vertical().spacing(4));
		LinearLayout presetRow = footer.addChild(LinearLayout.horizontal().spacing(6));
		apply = presetRow.addChild(button("presets.apply", b -> confirmApply()));
		delete = presetRow.addChild(button("presets.delete", b -> confirmDelete()));
		nameBox = presetRow.addChild(new EditBox(font, 0, 0, BUTTON_WIDTH + 30, 20, GuiText.t("presets.name")));
		nameBox.setHint(GuiText.t("presets.name"));
		nameBox.setMaxLength(ConfigFolder.MAX_NAME_LENGTH);
		nameBox.setResponder(text -> updateButtons());
		save = presetRow.addChild(button("presets.save", b -> savePreset()));
		save.setTooltip(Tooltip.create(GuiText.t("presets.save.tooltip")));

		LinearLayout shareRow = footer.addChild(LinearLayout.horizontal().spacing(6));
		shareRow.addChild(button("presets.copy", b -> copyString())).setTooltip(Tooltip.create(GuiText.t("presets.copy.tooltip")));
		Button paste = shareRow.addChild(button("presets.paste", b -> pasteString()));
		paste.setTooltip(Tooltip.create(GuiText.t("presets.paste.tooltip")));
		paste.active = ConfigCommandSender.canEdit();
		shareRow.addChild(button("presets.export_file", b -> exportFile()))
				.setTooltip(Tooltip.create(GuiText.t("presets.export_file.tooltip", ConfigFolder.EXPORTS.dir().toString())));
		Button importFile = shareRow.addChild(button("presets.import_file", b -> minecraft.gui.setScreen(new FileImportScreen(this))));
		importFile.active = ConfigCommandSender.canEdit();
		shareRow.addChild(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(BUTTON_WIDTH).build());

		layout.visitWidgets(this::addRenderableWidget);
		rebuildList();
		repositionElements();
		ClientSyncedConfig.addListener(onSync);
	}

	@Override
	protected void repositionElements() {
		layout.arrangeElements();
		if (list != null) {
			list.updateSize(width, layout);
		}
	}

	@Override
	public void removed() {
		ClientSyncedConfig.removeListener(onSync);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	private Button button(String key, Button.OnPress onPress) {
		return Button.builder(GuiText.t(key), onPress).width(BUTTON_WIDTH).build();
	}

	/** Built-in presets first, then the server's saved presets; refreshed when the server syncs. */
	private void rebuildList() {
		if (list == null) {
			return;
		}
		NamedEntryList.Row selected = list.selectedRow();
		List<NamedEntryList.Row> rows = new ArrayList<>();
		for (BuiltInPreset preset : BuiltInPreset.values()) {
			rows.add(new NamedEntryList.Row(preset.id(), GuiText.t("preset." + preset.id()), GuiText.t("preset." + preset.id() + ".desc")));
		}
		for (String name : ClientSyncedConfig.presets()) {
			rows.add(new NamedEntryList.Row(name, Component.literal(name), GuiText.t("presets.saved_detail")));
		}
		list.show(rows);
		if (selected != null) {
			list.select(selected.id());
		}
		updateButtons();
	}

	private void updateButtons() {
		NamedEntryList.Row row = list == null ? null : list.selectedRow();
		boolean canEdit = ConfigCommandSender.canEdit();
		if (apply != null) {
			apply.active = canEdit && row != null;
		}
		if (delete != null) {
			delete.active = canEdit && row != null && BuiltInPreset.byId(row.id()) == null;
		}
		if (save != null && nameBox != null) {
			String name = ConfigFolder.normalize(nameBox.getValue());
			save.active = canEdit && ConfigFolder.isValidName(name) && BuiltInPreset.byId(name) == null;
		}
	}

	private void confirmApply() {
		NamedEntryList.Row row = list == null ? null : list.selectedRow();
		if (row == null) {
			return;
		}
		BuiltInPreset builtIn = BuiltInPreset.byId(row.id());
		ConfigData preview = builtIn == null ? null : builtIn.build(ClientSyncedConfig.allDefaults());
		minecraft.gui.setScreen(ReplaceConfirmScreen.create(this, GuiText.t("presets.apply.confirm", row.title()), preview,
				() -> ConfigCommandSender.applyPreset(row.id())));
	}

	private void confirmDelete() {
		NamedEntryList.Row row = list == null ? null : list.selectedRow();
		if (row == null) {
			return;
		}
		minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
			if (confirmed) {
				ConfigCommandSender.deletePreset(row.id());
			}
			minecraft.gui.setScreen(this);
		}, GuiText.t("presets.delete.confirm", row.id()), GuiText.t("presets.delete.confirm.message")));
	}

	private void savePreset() {
		if (nameBox != null) {
			ConfigCommandSender.savePreset(ConfigFolder.normalize(nameBox.getValue()));
			nameBox.setValue("");
		}
	}

	private void copyString() {
		String text = Sharing.currentShareString();
		minecraft.keyboardHandler.setClipboard(text);
		toast(GuiText.t("presets.copied"), GuiText.t("presets.copied.detail", text.length()));
	}

	private void pasteString() {
		String text = minecraft.keyboardHandler.getClipboard().strip();
		ConfigData imported;
		try {
			imported = ConfigCodec.fromShareString(text);
		} catch (IllegalArgumentException e) {
			toast(GuiText.t("presets.import_failed"), Component.literal(e.getMessage()));
			return;
		}
		confirmImport(this, text, imported);
	}

	/** Asks, then sends the string as an import command; also used by the file import screen. */
	static void confirmImport(Screen back, String shareString, ConfigData imported) {
		if (!Sharing.fitsCommand(shareString)) {
			toast(GuiText.t("presets.import_failed"), GuiText.t("presets.too_long", shareString.length(), ConfigCommandSender.MAX_IMPORT_LENGTH));
			return;
		}
		Minecraft.getInstance().gui.setScreen(ReplaceConfirmScreen.create(back, GuiText.t("presets.import.confirm"), imported,
				() -> ConfigCommandSender.importString(shareString)));
	}

	private void exportFile() {
		try {
			String name = Sharing.exportToFile();
			toast(GuiText.t("presets.exported"), Component.literal(name + ".json"));
		} catch (IOException e) {
			EnchantmentConfig.LOGGER.warn("Could not export the config", e);
			toast(GuiText.t("presets.export_failed"), Component.literal(String.valueOf(e.getMessage())));
		}
	}

	static void toast(Component title, Component message) {
		Minecraft client = Minecraft.getInstance();
		SystemToast.addOrUpdate(client.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, title,
				message.copy().withStyle(ChatFormatting.GRAY));
	}

	/** Used by the client gametest. */
	public List<String> rowIdsForTesting() {
		return list == null ? List.of() : list.children().stream().map(entry -> entry.row().id()).toList();
	}

	/** Used by the client gametest. */
	public void selectForTesting(String id) {
		if (list != null) {
			list.select(id);
		}
	}

	/** Used by the client gametest: the apply button's action, without clicking. */
	public void applySelectedForTesting() {
		confirmApply();
	}
}
