package net.fagan.enchantmentconfig.command;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantment;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.apply.DataPackDefaults;
import net.fagan.enchantmentconfig.apply.DefinitionModifier;
import net.fagan.enchantmentconfig.config.AcquisitionSource;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;

/**
 * {@code /enchconfig}: inspect and edit the config in game. Every edit is saved to the file
 * immediately; the reply says when the change reaches the running game.
 */
public final class EnchConfigCommand {
	private static final String ENCHANTMENT = "enchantment";
	private static final String VALUE = "value";

	private EnchConfigCommand() { }

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		LiteralArgumentBuilder<CommandSourceStack> get = Commands.literal("get");
		LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set");
		GlobalSettingsCommand.addGet(get);
		GlobalSettingsCommand.addSet(set);
		EnchantabilityCommand.addGet(get);
		EnchantabilityCommand.addSet(set);
		LiteralArgumentBuilder<CommandSourceStack> reset = Commands.literal("reset");
		EnchantabilityCommand.addReset(reset);

		// Reading is open to everyone; anything that writes the file or reloads needs op (gamemaster level).
		dispatcher.register(Commands.literal("enchconfig")
				.then(Commands.literal("list").executes(c -> list(c.getSource())))
				.then(get
						.then(Commands.literal("global").then(Commands.literal("no_conflicts").executes(c -> getNoConflicts(c.getSource()))))
						.then(withGetSettings(enchantmentArgument().executes(c -> getAll(c.getSource(), enchantment(c))))))
				.then(set.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
						.then(Commands.literal("global").then(Commands.literal("no_conflicts")
								.then(Commands.argument(VALUE, BooleanArgument.bool()).executes(c -> setNoConflicts(c.getSource(), BooleanArgument.getBool(c, VALUE))))))
						.then(enchantmentArgument()
								.then(Commands.literal(Setting.ENABLED.id).then(Commands.argument(VALUE, BooleanArgument.bool())
										.executes(c -> change(c, Setting.ENABLED, s -> s.withEnabled(BooleanArgument.getBool(c, VALUE))))))
								.then(Commands.literal(Setting.MAX_LEVEL.id).then(Commands.argument(VALUE, IntegerArgument.integer(EnchantmentSettings.MIN_LEVEL, EnchantmentSettings.MAX_LEVEL))
										.executes(c -> change(c, Setting.MAX_LEVEL, s -> s.withMaxLevel(IntegerArgument.getInteger(c, VALUE))))))
								.then(Commands.literal(Setting.WEIGHT.id).then(Commands.argument(VALUE, IntegerArgument.integer(EnchantmentSettings.MIN_WEIGHT, EnchantmentSettings.MAX_WEIGHT))
										.executes(c -> change(c, Setting.WEIGHT, s -> s.withWeight(IntegerArgument.getInteger(c, VALUE))))))
								.then(itemSetting(Setting.SUPPORTED_ITEMS_ADD, true))
								.then(itemSetting(Setting.SUPPORTED_ITEMS_REMOVE, false))
								.then(conflictSetting(Setting.CONFLICTS_ADD, true))
								.then(conflictSetting(Setting.CONFLICTS_REMOVE, false))
								// 0 removes the cap: villagers sell up to the enchantment's max level again.
								.then(Commands.literal(Setting.TRADE_MAX_LEVEL.id).then(Commands.argument(VALUE, IntegerArgument.integer(0, EnchantmentSettings.MAX_LEVEL))
										.executes(c -> change(c, Setting.TRADE_MAX_LEVEL, s -> s.withTradeMaxLevel(tradeMaxLevel(IntegerArgument.getInteger(c, VALUE)))))))
								.then(sourceSetting(Setting.SOURCE_VILLAGER_TRADES, AcquisitionSource.VILLAGER_TRADES))
								.then(sourceSetting(Setting.SOURCE_LOOT, AcquisitionSource.LOOT))
								.then(sourceSetting(Setting.SOURCE_MOB_EQUIPMENT, AcquisitionSource.MOB_EQUIPMENT))))
				.then(PresetCommand.preset())
				.then(PresetCommand.export())
				.then(PresetCommand.importConfig())
				.then(Commands.literal("reload").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
						.executes(c -> reload(c.getSource())))
				.then(reset.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
						.then(Commands.literal("all").executes(c -> resetAll(c.getSource())))
						.then(enchantmentArgument().executes(c -> reset(c.getSource(), enchantment(c))))));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, Holder.Reference<?>> enchantmentArgument() {
		return Commands.argument(ENCHANTMENT, ResourceArgument.resource(Registries.ENCHANTMENT));
	}

	private static Holder.Reference<Enchantment> enchantment(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		return ResourceArgument.getEnchantment(context, ENCHANTMENT);
	}

	private static ArgumentBuilder<CommandSourceStack, ?> withGetSettings(RequiredArgumentBuilder<CommandSourceStack, Holder.Reference<?>> node) {
		for (Setting setting : Setting.values()) {
			node.then(Commands.literal(setting.id).executes(c -> get(c.getSource(), enchantment(c), setting)));
		}
		return node;
	}

	private static ArgumentBuilder<CommandSourceStack, ?> itemSetting(Setting setting, boolean add) {
		return Commands.literal(setting.id).then(Commands.argument(VALUE, ResourceArgument.resource(Registries.ITEM)).executes(c -> {
			Holder.Reference<Item> item = ResourceArgument.getResource(c, VALUE, Registries.ITEM);
			return change(c, setting, s -> s.withSupportedItem(item.key().identifier(), add));
		}));
	}

	private static ArgumentBuilder<CommandSourceStack, ?> sourceSetting(Setting setting, AcquisitionSource source) {
		return Commands.literal(setting.id).then(Commands.argument(VALUE, BooleanArgument.bool())
				.executes(c -> change(c, setting, s -> s.withSource(source, BooleanArgument.getBool(c, VALUE)))));
	}

	private static @Nullable Integer tradeMaxLevel(int value) {
		return value == 0 ? null : value;
	}

	private static ArgumentBuilder<CommandSourceStack, ?> conflictSetting(Setting setting, boolean add) {
		return Commands.literal(setting.id).then(Commands.argument(VALUE, ResourceArgument.resource(Registries.ENCHANTMENT)).executes(c -> {
			Holder.Reference<Enchantment> other = ResourceArgument.getEnchantment(c, VALUE);
			return change(c, setting, s -> s.withConflict(other.key().identifier(), add));
		}));
	}

	// --- read ---

	private static int list(CommandSourceStack source) {
		ConfigData config = ConfigManager.get();
		source.sendSuccess(() -> Messages.tr("list.header", "Enchantment Config (%s), no_conflicts=%s:", ConfigManager.path().getFileName().toString(), config.noConflicts()), false);
		GlobalSettingsCommand.summaryLines(config).forEach(line -> source.sendSuccess(() -> Component.literal(" " + line), false));
		source.sendSuccess(() -> Component.literal(" ").append(EnchantabilityCommand.summaryLine(config.enchantability())), false);
		config.enchantments().forEach((id, s) -> source.sendSuccess(() -> Component.literal(" ").append(summary(id, s)), false));
		return config.enchantments().size();
	}

	private static Component summary(Identifier id, EnchantmentSettings s) {
		MutableComponent line = Messages.tr("list.entry", "%s: %s, max_level %s, weight %s", id.toString(),
				s.enabled() ? Messages.tr("list.enabled", "enabled") : Messages.tr("list.disabled", "DISABLED"),
				Setting.MAX_LEVEL.format(s), Setting.WEIGHT.format(s));
		if (s.tradeMaxLevel() != null) {
			line.append(Messages.tr("list.trade_max_level", ", trade_max_level %s", s.tradeMaxLevel()));
		}
		for (AcquisitionSource source : AcquisitionSource.values()) {
			if (!s.sources().allows(source)) {
				line.append(Messages.tr("list.no_source", ", no %s", source.id()));
			}
		}
		int edits = s.supportedItemsAdd().size() + s.supportedItemsRemove().size() + s.conflictsAdd().size() + s.conflictsRemove().size();
		if (edits > 0) {
			line.append(Messages.tr("list.edits", ", %s item/conflict edits", edits));
		}
		if (DataPackDefaults.get(id) == null) {
			line.append(Messages.tr("list.not_loaded", " (not loaded)"));
		}
		return line;
	}

	private static int getAll(CommandSourceStack source, Holder.Reference<Enchantment> enchantment) {
		Identifier id = enchantment.key().identifier();
		EnchantmentSettings settings = settingsOf(ConfigManager.get(), id);
		source.sendSuccess(() -> Component.literal(id + ":"), false);
		for (Setting setting : Setting.values()) {
			source.sendSuccess(() -> Component.literal(" " + setting.id + " = ").append(setting.format(settings)), false);
		}
		source.sendSuccess(() -> Messages.tr("get.in_game", " in game now: max_level %s, weight %s", enchantment.value().getMaxLevel(), enchantment.value().getWeight()), false);
		return 1;
	}

	private static int get(CommandSourceStack source, Holder.Reference<Enchantment> enchantment, Setting setting) {
		Identifier id = enchantment.key().identifier();
		Component value = setting.format(settingsOf(ConfigManager.get(), id));
		source.sendSuccess(() -> Component.literal(id + " " + setting.id + " = ").append(value), false);
		return 1;
	}

	private static int getNoConflicts(CommandSourceStack source) {
		source.sendSuccess(() -> Component.literal("no_conflicts = " + ConfigManager.get().noConflicts()), false);
		return 1;
	}

	// --- write ---

	private static int change(CommandContext<CommandSourceStack> context, Setting setting, UnaryOperator<EnchantmentSettings> edit) throws CommandSyntaxException {
		CommandSourceStack source = context.getSource();
		Identifier id = enchantment(context).key().identifier();
		if (!save(source, config -> config.with(id, edit.apply(settingsOf(config, id))))) {
			return 0;
		}

		Component value = setting.format(settingsOf(ConfigManager.get(), id));
		source.sendSuccess(() -> Messages.tr("set", "Set %s = %s (%s)", id + " " + setting.id, value, setting.timing.description()), true);
		if (setting.timing == Setting.Timing.DATA_RELOAD) {
			reloadDataPacks(source);
		}
		return 1;
	}

	private static int setNoConflicts(CommandSourceStack source, boolean value) {
		if (!save(source, config -> config.withNoConflicts(value))) {
			return 0;
		}
		source.sendSuccess(() -> Messages.tr("set", "Set %s = %s (%s)", "no_conflicts", value, Setting.Timing.IMMEDIATE.description()), true);
		return 1;
	}

	private static int reset(CommandSourceStack source, Holder.Reference<Enchantment> enchantment) {
		Identifier id = enchantment.key().identifier();
		if (!save(source, config -> config.with(id, defaultsOf(id)))) {
			return 0;
		}
		source.sendSuccess(() -> Messages.tr("reset", "Reset %s to its data pack values. %s", id.toString(), timingNote()), true);
		reloadDataPacks(source);
		return 1;
	}

	private static int resetAll(CommandSourceStack source) {
		boolean saved = save(source, config -> {
			Map<Identifier, EnchantmentSettings> reset = new LinkedHashMap<>();
			config.enchantments().keySet().forEach(id -> reset.put(id, defaultsOf(id)));
			return ConfigData.EMPTY.withEnchantments(reset);
		});
		if (!saved) {
			return 0;
		}
		source.sendSuccess(() -> Messages.tr("reset_all", "Reset every enchantment, no_conflicts, the anvil, grindstone and enchanting table rules, existing_items, enchantability, villager_trades, loot and mob_equipment. %s", timingNote()), true);
		reloadDataPacks(source);
		return 1;
	}

	private static int reload(CommandSourceStack source) {
		if (!ConfigManager.reloadFromDisk()) {
			source.sendFailure(Messages.tr("reload.invalid", "The config file is not valid; the previous settings stay active. See the server log for the error."));
			return 0;
		}

		reloadDataPacks(source);
		List<Identifier> pending = pendingRestart();
		source.sendSuccess(() -> Messages.tr("reload", "Reloaded %s. %s", ConfigManager.path().getFileName().toString(), timingNote()), true);
		if (!pending.isEmpty()) {
			source.sendSuccess(() -> Messages.tr("reload.pending", "%s enchantment(s) have max_level/weight changes waiting for a restart: %s", pending.size(), pending.toString()), false);
		}
		PresetCommand.sendWarnings(source, ConfigManager.get());
		return 1;
	}

	// --- helpers ---

	static boolean save(CommandSourceStack source, UnaryOperator<ConfigData> change) {
		try {
			ConfigManager.update(change);
			return true;
		} catch (IOException e) {
			EnchantmentConfig.LOGGER.warn("Could not save config: {}", e.getMessage());
			source.sendFailure(Messages.tr("save.failed", "Could not save config: %s", String.valueOf(e.getMessage())));
			return false;
		} catch (IllegalArgumentException e) {
			// A model limit (e.g. list size) was hit; the snapshot and file are unchanged.
			source.sendFailure(Messages.tr("save.invalid", "Not changed: %s", String.valueOf(e.getMessage())));
			return false;
		}
	}

	/** Rebuilds tags (and re-reads the file, via the reload event) so "enabled" changes reach the game and clients. */
	static void reloadDataPacks(CommandSourceStack source) {
		source.getServer().reloadResources(source.getServer().getPackRepository().getSelectedIds()).exceptionally(throwable -> {
			EnchantmentConfig.LOGGER.warn("Data pack reload failed", throwable);
			source.sendFailure(Messages.tr("reload.failed", "Data pack reload failed; see the server log"));
			return null;
		});
	}

	private static Component timingNote() {
		return Messages.tr("timing.note", "enabled/enchantability: %s; conflicts/supported_items, anvil/grindstone/enchanting_table/existing_items/villager_trades/loot/mob_equipment/trade_max_level/sources: %s; max_level/weight: %s.",
				Setting.Timing.DATA_RELOAD.description(), Setting.Timing.IMMEDIATE.description(), Setting.Timing.RESTART.description());
	}

	private static EnchantmentSettings settingsOf(ConfigData config, Identifier id) {
		EnchantmentSettings settings = config.get(id);
		return settings != null ? settings : defaultsOf(id);
	}

	private static EnchantmentSettings defaultsOf(Identifier id) {
		EnchantmentSettings defaults = DataPackDefaults.get(id);
		return defaults != null ? defaults : EnchantmentSettings.of(null, null);
	}

	/** Enchantments whose definition settings differ from the ones the registry was built with. */
	private static List<Identifier> pendingRestart() {
		ConfigData applied = DefinitionModifier.appliedConfig();
		ConfigData current = ConfigManager.get();
		return current.enchantments().keySet().stream()
				.filter(id -> DataPackDefaults.get(id) != null)
				.filter(id -> !definitionOf(settingsOf(applied, id), id).equals(definitionOf(settingsOf(current, id), id)))
				.toList();
	}

	/** The definition-affecting part of the settings, with unset values resolved to the data pack's. */
	private static List<Object> definitionOf(EnchantmentSettings s, Identifier id) {
		EnchantmentSettings defaults = defaultsOf(id);
		return List.of(
				Objects.requireNonNullElse(s.maxLevel(), Objects.requireNonNullElse(defaults.maxLevel(), -1)),
				Objects.requireNonNullElse(s.weight(), Objects.requireNonNullElse(defaults.weight(), -1)));
	}
}
