package net.fagan.enchantmentconfig.client.gui.yacl;

import java.util.List;
import java.util.Locale;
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
import net.fagan.enchantmentconfig.config.AcquisitionSource;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.network.ConfigSyncPayload;

/**
 * The YACL screen for one enchantment: every per-enchantment setting the {@code /enchconfig set}
 * command offers, plus a button that resets the whole enchantment on the server. YACL's own reset
 * arrow on each option restores that option's default.
 */
public final class EnchantmentScreenFactory {
	private static final String RESTART = "Takes effect after the server (or world) restarts.";
	private static final String RELOAD = "Applied right away; the server reloads its data packs.";

	private EnchantmentScreenFactory() { }

	public static Screen create(Screen parent, EnchantmentInfo info) {
		return YaclOptions.liveScreen(() -> builder(info), parent);
	}

	private static YetAnotherConfigLib.Builder builder(EnchantmentInfo info) {
		Identifier id = info.id();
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

		ConfigCategory.Builder general = ConfigCategory.createBuilder().name(Component.literal("Settings"))
				.option(YaclOptions.bool("Enabled",
						YaclOptions.describe("When off, the enchantment cannot be obtained from the enchanting table, loot, trades or mobs.",
								true, settings.get().enabled(), RELOAD),
						true, () -> settings.get().enabled(), v -> send(id, "enabled", v)))
				.option(YaclOptions.integer("Max level",
						YaclOptions.describe("Highest level the enchantment can have.", defaultMaxLevel, maxLevel.get(),
								restartNote(maxLevel.get(), enchantment.getMaxLevel())),
						EnchantmentSettings.MIN_LEVEL, EnchantmentSettings.MAX_LEVEL, defaultMaxLevel, maxLevel, v -> send(id, "max_level", v)))
				.option(YaclOptions.integer("Weight",
						YaclOptions.describe("How often the enchantment is picked relative to others (vanilla: 1 very rare to 10 common).",
								defaultWeight, weight.get(), restartNote(weight.get(), enchantment.getWeight())),
						EnchantmentSettings.MIN_WEIGHT, EnchantmentSettings.MAX_WEIGHT, defaultWeight, weight, v -> send(id, "weight", v)))
				.option(YaclOptions.integer("Trade max level",
						YaclOptions.describe("Highest level librarians sell. 0 means no cap (up to the max level).", 0, tradeMaxLevel.get()),
						0, EnchantmentSettings.MAX_LEVEL, 0, tradeMaxLevel, v -> send(id, "trade_max_level", v)))
				.group(sourcesGroup(id, settings))
				.group(overrideList("Extra conflicts", "Enchantments that become incompatible with this one (ids such as minecraft:mending).",
						conflicts(info, settings.get()), true, (other, add) -> send(id, add ? "conflicts_add" : "conflicts_remove", other)))
				.group(overrideList("Removed conflicts", "Data pack conflicts that no longer apply, so both enchantments can be combined.",
						conflicts(info, settings.get()), false, (other, add) -> send(id, add ? "conflicts_add" : "conflicts_remove", other)))
				.group(overrideList("Extra supported items", "Items this enchantment can also be applied to (ids such as minecraft:shears).",
						supportedItems(info, settings.get()), true, (item, add) -> send(id, add ? "supported_items_add" : "supported_items_remove", item)))
				.group(overrideList("Removed supported items", "Items the data pack allows that this enchantment can no longer be applied to.",
						supportedItems(info, settings.get()), false, (item, add) -> send(id, add ? "supported_items_add" : "supported_items_remove", item)))
				.option(ButtonOption.createBuilder()
						.name(Component.literal("Reset this enchantment"))
						.text(Component.literal("Reset"))
						.description(OptionDescription.of(Component.literal("Sends /enchconfig reset " + id
								+ ": every setting of this enchantment goes back to its data pack value on the server. " + RESTART
								+ " (for max level and weight)")))
						.action((screen, button) -> ConfigCommandSender.resetEnchantment(id))
						.available(ConfigCommandSender.canEdit())
						.build());

		return YetAnotherConfigLib.createBuilder()
				.title(Component.literal(info.name() + " (" + id + ")"))
				.category(general.build());
	}

	private static OptionGroup sourcesGroup(Identifier id, Supplier<EnchantmentSettings> settings) {
		OptionGroup.Builder group = OptionGroup.createBuilder().name(Component.literal("Random sources"))
				.description(OptionDescription.of(Component.literal("Where the enchantment can appear at random, besides the enchanting table.")));
		for (AcquisitionSource source : AcquisitionSource.values()) {
			boolean current = settings.get().sources().allows(source);
			group.option(YaclOptions.bool(sourceName(source),
					YaclOptions.describe("Allow this enchantment from " + sourceName(source).toLowerCase(Locale.ROOT) + ".", true, current),
					true, () -> settings.get().sources().allows(source), v -> send(id, "sources." + source.id(), v)));
		}
		return group.build();
	}

	/**
	 * One half of an override pair. YACL saves the two halves one after the other, before the server
	 * has answered, so each half keeps the other half as it was; each only changes ids in its own list.
	 */
	private static ListOption<String> overrideList(String name, String what, OverrideLists lists, boolean added, BiConsumer<Identifier, Boolean> send) {
		List<String> current = added ? lists.shownAdded() : lists.shownRemoved();
		return ListOption.<String>createBuilder()
				.name(Component.literal(name))
				.description(YaclOptions.describe(what, "[]", current.isEmpty() ? "[]" : current.toString()))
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

	private static String restartNote(int configured, int inGame) {
		return configured == inGame ? RESTART : RESTART + " In game now: " + inGame + " (restart pending).";
	}

	private static String sourceName(AcquisitionSource source) {
		return switch (source) {
			case VILLAGER_TRADES -> "Villager trades";
			case LOOT -> "Loot";
			case MOB_EQUIPMENT -> "Mob equipment";
		};
	}

	private static void send(Identifier id, String setting, Object value) {
		ConfigCommandSender.setEnchantment(id, setting, value);
	}
}
