package net.fagan.enchantmentconfig.client.gui.yacl;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import dev.isxander.yacl3.api.ButtonOption;
import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.ListOption;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.StringControllerBuilder;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.Enchantment;

import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.client.gui.ConfigCommandSender;
import net.fagan.enchantmentconfig.client.gui.EnchantmentInfo;
import net.fagan.enchantmentconfig.client.gui.GuiText;
import net.fagan.enchantmentconfig.config.BalanceWarnings;
import net.fagan.enchantmentconfig.config.AcquisitionSource;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.network.ConfigSyncPayload;

/**
 * The YACL screen for one enchantment: every per-enchantment setting the {@code /enchconfig set}
 * command offers, plus a button that resets the whole enchantment on the server. YACL's own reset
 * arrow on each option restores that option's default.
 */
public final class EnchantmentScreenFactory {
	private EnchantmentScreenFactory() { }

	public static Screen create(Screen parent, EnchantmentInfo info) {
		return YaclOptions.liveScreen(() -> builder(info), parent);
	}

	private static YetAnotherConfigLib.Builder builder(EnchantmentInfo info) {
		Identifier id = info.id();
		String target = BalanceWarnings.enchantmentTarget(id);
		Enchantment enchantment = info.holder().value();
		Supplier<EnchantmentSettings> settings = () -> {
			EnchantmentSettings s = ClientSyncedConfig.get().get(id);
			return s != null ? s : EnchantmentSettings.of(null, null);
		};
		ConfigSyncPayload.DataPackValues defaults = ClientSyncedConfig.defaults(id);
		int defaultMaxLevel = defaults != null ? defaults.maxLevel() : enchantment.getMaxLevel();
		int defaultWeight = defaults != null ? defaults.weight() : enchantment.getWeight();
		Supplier<Integer> maxLevel = () -> settings.get().maxLevel() != null ? settings.get().maxLevel() : defaultMaxLevel;
		Supplier<Integer> weight = () -> settings.get().weight() != null ? settings.get().weight() : defaultWeight;
		Supplier<Integer> tradeMaxLevel = () -> settings.get().tradeMaxLevel() != null ? settings.get().tradeMaxLevel() : 0;

		ConfigCategory.Builder general = ConfigCategory.createBuilder().name(GuiText.t("enchantment.category"))
				.option(YaclOptions.bool(name("enabled", target),
						YaclOptions.describe(GuiText.t("enchantment.enabled.desc"), true, settings.get().enabled(), target, GuiText.t("enchantment.reload")),
						true, () -> settings.get().enabled(), v -> send(id, "enabled", v)))
				.option(YaclOptions.integer(name("max_level", target),
						YaclOptions.describe(GuiText.t("enchantment.max_level.desc"), defaultMaxLevel, maxLevel.get(), target,
								restartNote(maxLevel.get(), enchantment.getMaxLevel())),
						EnchantmentSettings.MIN_LEVEL, EnchantmentSettings.MAX_LEVEL, defaultMaxLevel, maxLevel, v -> send(id, "max_level", v)))
				.option(YaclOptions.integer(GuiText.t("enchantment.weight"),
						YaclOptions.describe(GuiText.t("enchantment.weight.desc"), defaultWeight, weight.get(), "",
								restartNote(weight.get(), enchantment.getWeight())),
						EnchantmentSettings.MIN_WEIGHT, EnchantmentSettings.MAX_WEIGHT, defaultWeight, weight, v -> send(id, "weight", v)))
				.option(YaclOptions.integer(GuiText.t("enchantment.trade_max_level"),
						YaclOptions.describe(GuiText.t("enchantment.trade_max_level.desc"), 0, tradeMaxLevel.get(), ""),
						0, EnchantmentSettings.MAX_LEVEL, 0, tradeMaxLevel, v -> send(id, "trade_max_level", v)))
				.group(sourcesGroup(id, settings))
				.group(overrideList("conflicts_added", target, conflicts(info, settings.get()), true,
						(other, add) -> send(id, add ? "conflicts_add" : "conflicts_remove", other)))
				.group(overrideList("conflicts_removed", target, conflicts(info, settings.get()), false,
						(other, add) -> send(id, add ? "conflicts_add" : "conflicts_remove", other)))
				.group(overrideList("items_added", "", supportedItems(info, settings.get()), true,
						(item, add) -> send(id, add ? "supported_items_add" : "supported_items_remove", item)))
				.group(overrideList("items_removed", "", supportedItems(info, settings.get()), false,
						(item, add) -> send(id, add ? "supported_items_add" : "supported_items_remove", item)))
				.option(ButtonOption.createBuilder()
						.name(GuiText.t("enchantment.reset"))
						.text(GuiText.t("enchantment.reset.button"))
						.description(OptionDescription.of(GuiText.t("enchantment.reset.desc", id.toString())))
						.action((screen, button) -> ConfigCommandSender.resetEnchantment(id))
						.available(ConfigCommandSender.canEdit())
						.build());

		return YetAnotherConfigLib.createBuilder()
				.title(Component.literal(info.name() + " (" + id + ")"))
				.category(general.build());
	}

	private static Component name(String key, String target) {
		return YaclOptions.name(GuiText.t("enchantment." + key), target);
	}

	private static OptionGroup sourcesGroup(Identifier id, Supplier<EnchantmentSettings> settings) {
		OptionGroup.Builder group = OptionGroup.createBuilder().name(GuiText.t("enchantment.sources"))
				.description(OptionDescription.of(GuiText.t("enchantment.sources.desc")));
		for (AcquisitionSource source : AcquisitionSource.values()) {
			boolean current = settings.get().sources().allows(source);
			group.option(YaclOptions.bool(GuiText.t("source." + source.id()),
					YaclOptions.describe(GuiText.t("enchantment.source.desc", GuiText.t("source." + source.id())), true, current, ""),
					true, () -> settings.get().sources().allows(source), v -> send(id, "sources." + source.id(), v)));
		}
		return group.build();
	}

	/**
	 * One half of an override pair. YACL saves the two halves one after the other, before the server
	 * has answered, so each half keeps the other half as it was; each only changes ids in its own list.
	 */
	private static ListOption<String> overrideList(String key, String target, OverrideLists lists, boolean added, BiConsumer<Identifier, Boolean> send) {
		List<String> current = added ? lists.shownAdded() : lists.shownRemoved();
		return ListOption.<String>createBuilder()
				.name(GuiText.t("enchantment." + key))
				.description(YaclOptions.describe(GuiText.t("enchantment." + key + ".desc"), "[]", current.isEmpty() ? "[]" : current.toString(), target))
				.binding(YaclOptions.binding(List.of(), () -> current, edited -> lists.apply(
						added ? edited : lists.shownAdded(), added ? lists.shownRemoved() : edited, send)))
				.controller(StringControllerBuilder::create)
				.initial("")
				.available(ConfigCommandSender.canEdit())
				.collapsed(current.isEmpty())
				.build();
	}

	private static OverrideLists conflicts(EnchantmentInfo info, EnchantmentSettings settings) {
		return new OverrideLists(settings.conflictsAdd(), settings.conflictsRemove(),
				other -> info.holder().value().exclusiveSet().stream().anyMatch(holder -> holder.is(other)));
	}

	private static OverrideLists supportedItems(EnchantmentInfo info, EnchantmentSettings settings) {
		return new OverrideLists(settings.supportedItemsAdd(), settings.supportedItemsRemove(),
				item -> info.holder().value().definition().supportedItems().stream().anyMatch(holder -> holder.is(item)));
	}

	private static Component restartNote(int configured, int inGame) {
		return configured == inGame ? GuiText.t("enchantment.restart") : GuiText.t("enchantment.restart_pending", inGame);
	}

	private static void send(Identifier id, String setting, Object value) {
		ConfigCommandSender.setEnchantment(id, setting, value);
	}
}
