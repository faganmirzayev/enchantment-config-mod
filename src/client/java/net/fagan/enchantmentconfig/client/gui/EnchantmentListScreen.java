package net.fagan.enchantmentconfig.client.gui;

import java.util.List;
import java.util.function.Consumer;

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

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;

/**
 * Entry screen of the config GUI: every enchantment of the connected server, with a search box and
 * mod and item-type filters, because modpacks can have hundreds. Picking one opens its settings;
 * the footer opens the global settings or resets everything. Built from vanilla widgets so it works
 * even without YACL, which only the settings screens need.
 */
public class EnchantmentListScreen extends Screen {
	private static final Component TITLE = Component.literal("Enchantment Config");
	private static final Component SEARCH_HINT = Component.literal("Search name, id or mod").withStyle(EditBox.SEARCH_HINT_STYLE);
	private static final int ROW_HEIGHT = 24;

	private final @Nullable Screen parent;
	private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 66, 33);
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
		LinearLayout filters = header.addChild(LinearLayout.horizontal().spacing(6));
		EditBox search = filters.addChild(new EditBox(font, 0, 0, 150, 20, SEARCH_HINT));
		search.setHint(SEARCH_HINT);
		search.setValue(filter.query());
		search.setResponder(text -> applyFilter(filter.withQuery(text)));
		filters.addChild(filterButton("Mod", EnchantmentFilter.choices(infos, EnchantmentInfo::modName), filter.mod(),
				value -> applyFilter(filter.withMod(value))));
		filters.addChild(filterButton("Items", EnchantmentInfo.itemTypeChoices(infos), filter.itemType(),
				value -> applyFilter(filter.withItemType(value))));

		list = layout.addToContents(new EnchantmentList());

		LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
		Button global = footer.addChild(Button.builder(Component.literal("Global settings"), b -> openGlobal()).width(110).build());
		global.active = ClientSyncedConfig.status() == ClientSyncedConfig.Status.RECEIVED && ConfigScreens.hasYacl();
		Button resetAll = footer.addChild(Button.builder(Component.literal("Reset everything"), b -> confirmResetAll()).width(110).build());
		resetAll.active = ConfigCommandSender.canEdit();
		resetAll.setTooltip(Tooltip.create(Component.literal("Resets every enchantment and every global setting to vanilla/data pack values on the server.")));
		footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(110).build());

		layout.visitWidgets(this::addRenderableWidget);
		applyFilter(filter);
		repositionElements();
		setInitialFocus(search);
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
					? Component.literal(infos.size() + " enchantments. Changes are sent to the server as /enchconfig commands.").withStyle(ChatFormatting.GRAY)
					: Component.literal("Read-only: only operators can change these settings.").withStyle(ChatFormatting.YELLOW);
			case SERVER_WITHOUT_MOD -> Component.literal("This server does not run Enchantment Config.").withStyle(ChatFormatting.YELLOW);
			case UNSUPPORTED_PROTOCOL -> Component.literal("This server runs a different Enchantment Config version.").withStyle(ChatFormatting.YELLOW);
			case AWAITING, DISCONNECTED -> Component.literal("Join a world or server to see its enchantment settings.").withStyle(ChatFormatting.YELLOW);
		};
	}

	private CycleButton<String> filterButton(String name, List<String> values, String current, Consumer<String> onChange) {
		String initial = values.contains(current) ? current : EnchantmentFilter.ANY;
		return CycleButton.<String>builder(value -> Component.literal(value.isEmpty() ? "Any" : value), initial)
				.withValues(values)
				.create(0, 0, 110, 20, Component.literal(name), (button, value) -> onChange.accept(value));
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
		}, Component.literal("Reset everything?"),
				Component.literal("Every enchantment and every global setting on the server goes back to vanilla/data pack values. "
						+ "Max level and weight changes take effect after a server restart.")));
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
						: Component.literal(info.name()).withStyle(ChatFormatting.RED).append(Component.literal(" (disabled)").withStyle(ChatFormatting.RED));
				String levels = "max " + info.holder().value().getMaxLevel() + ", weight " + info.holder().value().getWeight();
				int x = getContentX();
				int y = getContentY();
				graphics.text(font, name, x, y + 1, 0xFFFFFFFF);
				graphics.text(font, levels, getContentRight() - font.width(levels), y + 1, 0xFFA0A0A0);
				graphics.text(font, info.id() + "  ·  " + info.modName() + "  ·  " + String.join(", ", info.itemTypes()), x, y + 12, 0xFF808080);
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
