package net.fagan.enchantmentconfig.client.gui;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.client.ClientSettings;
import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.config.BalanceWarnings;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;

/**
 * Entry screen of the config GUI: every enchantment of the connected server, with a search box and
 * mod and item-type filters, because modpacks can have hundreds. Picking one opens its settings;
 * the footer opens the global settings or resets everything. Built from vanilla widgets so it works
 * even without YACL, which only the settings screens need.
 */
public class EnchantmentListScreen extends Screen {
	private static final Component TITLE = GuiText.t("title");
	private static final Component SEARCH_HINT = GuiText.t("list.search").withStyle(EditBox.SEARCH_HINT_STYLE);
	private static final int FOOTER_BUTTON_WIDTH = 120;
	private static final int ROW_HEIGHT = 24;

	private final @Nullable Screen parent;
	private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 78, 56);
	private final Runnable onSync = this::updateWarnings;
	private @Nullable StringWidget warningsLine;
	private List<EnchantmentInfo> infos = List.of();
	private EnchantmentFilter filter = EnchantmentFilter.NONE;
	private @Nullable EnchantmentList list;

	public EnchantmentListScreen(@Nullable Screen parent) {
		super(TITLE);
		this.parent = parent;
	}

	@Override
	protected void init() {
		ClientPacketListener connection = minecraft.getConnection();
		infos = connection != null && ClientSyncedConfig.status() == ClientSyncedConfig.Status.RECEIVED
				? EnchantmentInfo.load(connection.registryAccess())
				: List.of();

		LinearLayout header = layout.addToHeader(LinearLayout.vertical().spacing(4));
		header.defaultCellSetting().alignHorizontallyCenter();
		header.addChild(new StringWidget(title, font));
		header.addChild(new StringWidget(statusLine(), font));
		warningsLine = header.addChild(new StringWidget(Component.empty(), font));
		LinearLayout filters = header.addChild(LinearLayout.horizontal().spacing(6));
		EditBox search = filters.addChild(new EditBox(font, 0, 0, 150, 20, SEARCH_HINT));
		search.setHint(SEARCH_HINT);
		search.setValue(filter.query());
		search.setResponder(text -> applyFilter(filter.withQuery(text)));
		filters.addChild(filterButton(GuiText.t("list.filter.mod"), EnchantmentFilter.choices(infos, EnchantmentInfo::modName), filter.mod(),
				Component::literal, value -> applyFilter(filter.withMod(value))));
		filters.addChild(filterButton(GuiText.t("list.filter.items"), EnchantmentInfo.itemTypeChoices(infos), filter.itemType(),
				EnchantmentInfo::itemTypeName, value -> applyFilter(filter.withItemType(value))));

		list = layout.addToContents(new EnchantmentList());

		LinearLayout footer = layout.addToFooter(LinearLayout.vertical().spacing(4));
		LinearLayout serverRow = footer.addChild(LinearLayout.horizontal().spacing(8));
		Button global = serverRow.addChild(Button.builder(GuiText.t("list.global"), b -> openGlobal()).width(FOOTER_BUTTON_WIDTH).build());
		global.active = ClientSyncedConfig.status() == ClientSyncedConfig.Status.RECEIVED && ConfigScreens.hasYacl();
		Button presets = serverRow.addChild(Button.builder(GuiText.t("list.presets"), b -> minecraft.gui.setScreen(new PresetsScreen(this))).width(FOOTER_BUTTON_WIDTH).build());
		presets.active = ClientSyncedConfig.status() == ClientSyncedConfig.Status.RECEIVED;
		Button resetAll = serverRow.addChild(Button.builder(GuiText.t("list.reset_all"), b -> confirmResetAll()).width(FOOTER_BUTTON_WIDTH).build());
		resetAll.active = ConfigCommandSender.canEdit();
		resetAll.setTooltip(Tooltip.create(GuiText.t("list.reset_all.tooltip")));
		LinearLayout clientRow = footer.addChild(LinearLayout.horizontal().spacing(8));
		clientRow.addChild(CycleButton.onOffBuilder(ClientSettings.bookDescriptions())
				.withTooltip(value -> Tooltip.create(GuiText.t("list.book_descriptions.tooltip")))
				.create(0, 0, FOOTER_BUTTON_WIDTH * 2 + 8, 20, GuiText.t("list.book_descriptions"), (button, value) -> ClientSettings.setBookDescriptions(value)));
		clientRow.addChild(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(FOOTER_BUTTON_WIDTH).build());

		layout.visitWidgets(this::addRenderableWidget);
		applyFilter(filter);
		updateWarnings();
		repositionElements();
		setInitialFocus(search);
		ClientSyncedConfig.addListener(onSync);
	}

	@Override
	public void removed() {
		ClientSyncedConfig.removeListener(onSync);
	}

	/** Shows how many balance warnings the server's config raises, with the list as a tooltip. */
	private void updateWarnings() {
		if (warningsLine == null) {
			return;
		}
		List<BalanceWarnings.Warning> warnings = ClientSyncedConfig.status() == ClientSyncedConfig.Status.RECEIVED ? Sharing.currentWarnings() : List.of();
		if (warnings.isEmpty()) {
			warningsLine.setMessage(Component.empty());
			warningsLine.setTooltip(null);
		} else {
			warningsLine.setMessage(GuiText.t("warnings.count", warnings.size()).withStyle(ChatFormatting.GOLD));
			warningsLine.setTooltip(Tooltip.create(warningsText(warnings)));
		}
		layout.arrangeElements();
	}

	/** The warnings as one multi-line text, for tooltips and the global screen. */
	static Component warningsText(List<BalanceWarnings.Warning> warnings) {
		MutableComponent text = Component.empty();
		for (int i = 0; i < warnings.size(); i++) {
			text.append(i == 0 ? "- " : "\n- ").append(warnings.get(i).message());
		}
		return text;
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

	private Component statusLine() {
		return switch (ClientSyncedConfig.status()) {
			case RECEIVED -> ConfigCommandSender.canEdit()
					? GuiText.t("status.editable", infos.size()).withStyle(ChatFormatting.GRAY)
					: GuiText.t("status.read_only").withStyle(ChatFormatting.YELLOW);
			case SERVER_WITHOUT_MOD -> GuiText.t("status.server_without_mod").withStyle(ChatFormatting.YELLOW);
			case UNSUPPORTED_PROTOCOL -> GuiText.t("status.unsupported_protocol").withStyle(ChatFormatting.YELLOW);
			case TOO_LARGE -> GuiText.t("status.too_large").withStyle(ChatFormatting.YELLOW);
			case AWAITING, DISCONNECTED -> GuiText.t("status.disconnected").withStyle(ChatFormatting.YELLOW);
		};
	}

	private CycleButton<String> filterButton(Component name, List<String> values, String current, Function<String, Component> label, Consumer<String> onChange) {
		String initial = values.contains(current) ? current : EnchantmentFilter.ANY;
		return CycleButton.<String>builder(value -> value.isEmpty() ? GuiText.t("list.filter.any") : label.apply(value), initial)
				.withValues(values)
				.create(0, 0, 110, 20, name, (button, value) -> onChange.accept(value));
	}

	private void applyFilter(EnchantmentFilter newFilter) {
		filter = newFilter;
		if (list != null) {
			list.show(infos.stream().filter(filter).toList());
		}
	}

	private void open(EnchantmentInfo info) {
		if (!ConfigScreens.hasYacl()) {
			ConfigScreens.showYaclMissing(this);
			return;
		}
		minecraft.gui.setScreen(ConfigScreens.enchantmentScreen(this, info));
	}

	private void openGlobal() {
		minecraft.gui.setScreen(ConfigScreens.globalScreen(this));
	}

	private void confirmResetAll() {
		minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
			if (confirmed) {
				ConfigCommandSender.resetAll();
			}
			minecraft.gui.setScreen(this);
		}, GuiText.t("list.reset_all.confirm"), GuiText.t("list.reset_all.confirm.message")));
	}

	private class EnchantmentList extends ObjectSelectionList<EnchantmentList.Entry> {
		EnchantmentList() {
			super(EnchantmentListScreen.this.minecraft, EnchantmentListScreen.this.width, layout.getContentHeight(), layout.getHeaderHeight(), ROW_HEIGHT);
		}

		void show(List<EnchantmentInfo> shown) {
			replaceEntries(shown.stream().map(Entry::new).toList());
			refreshScrollAmount();
		}

		@Override
		public int getRowWidth() {
			return Math.min(340, width - 20);
		}

		class Entry extends ObjectSelectionList.Entry<Entry> {
			/** Space kept between the name and the "max/weight" text. */
			private static final int NAME_GAP = 8;
			private final EnchantmentInfo info;

			Entry(EnchantmentInfo info) {
				this.info = info;
			}

			@Override
			public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
				// Read the synced config on every frame, so the row updates as soon as the server confirms an edit.
				EnchantmentSettings settings = ClientSyncedConfig.get().get(info.id());
				boolean enabled = settings == null || settings.enabled();
				Component name = enabled
						? Component.literal(info.name())
						: Component.literal(info.name()).withStyle(ChatFormatting.RED).append(GuiText.t("list.disabled").withStyle(ChatFormatting.RED));
				Component levels = GuiText.t("list.levels", info.holder().value().getMaxLevel(), info.holder().value().getWeight());
				int x = getContentX();
				int y = getContentY();
				int levelsWidth = font.width(levels);
				graphics.text(font, levels, getContentRight() - levelsWidth, y + 1, 0xFFA0A0A0);
				// The name stops short of "max/weight", and the details line at the row's edge, so
				// long modded names and long item lists don't run under the other text or the scrollbar.
				boolean nameCut = RowText.draw(graphics, font, name, x, y + 1, getContentWidth() - levelsWidth - NAME_GAP, 0xFFFFFFFF);
				MutableComponent details = Component.literal(info.id() + "  ·  " + info.modName() + "  ·  ");
				for (int i = 0; i < info.itemTypes().size(); i++) {
					details.append(i == 0 ? "" : ", ").append(EnchantmentInfo.itemTypeName(info.itemTypes().get(i)));
				}
				boolean detailsCut = RowText.draw(graphics, font, details, x, y + 12, getContentWidth(), 0xFF808080);
				if (hovered && (nameCut || detailsCut)) {
					RowText.tooltip(graphics, font, List.of(name, details.copy().withStyle(ChatFormatting.GRAY)));
				}
			}

			@Override
			public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
				if (!event.isLeftMouse()) {
					return false;
				}
				setSelected(this);
				open(info);
				return true;
			}

			@Override
			public boolean keyPressed(KeyEvent event) {
				if (event.isSelection()) {
					open(info);
					return true;
				}
				return super.keyPressed(event);
			}

			@Override
			public Component getNarration() {
				return Component.literal(info.name());
			}
		}
	}

	/** Used by the client gametest to drive the screen without clicking. */
	public List<EnchantmentInfo> visibleForTesting() {
		return list == null ? List.of() : list.children().stream().map(entry -> entry.info).toList();
	}

	/** Used by the client gametest. */
	public void setFilterForTesting(EnchantmentFilter newFilter) {
		applyFilter(newFilter);
	}
}
