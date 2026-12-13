package net.fagan.enchantmentconfig.command;

import java.io.IOException;
import java.util.List;
import java.util.stream.Stream;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.apply.DataPackDefaults;
import net.fagan.enchantmentconfig.config.BalanceWarnings;
import net.fagan.enchantmentconfig.config.ConfigCodec;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.network.ConfigSync;
import net.fagan.enchantmentconfig.preset.BuiltInPreset;
import net.fagan.enchantmentconfig.preset.ConfigFolder;

/**
 * {@code /enchconfig preset|export|import}: built-in and saved presets, and sharing the config as a
 * file in the server's config folder or as a copyable string. Applying or importing replaces the
 * whole config, like {@code reset all}; anything that writes needs op, reading does not.
 */
final class PresetCommand {
	private static final String NAME = "name";
	private static final String TEXT = "text";
	private static final SuggestionProvider<CommandSourceStack> ALL_PRESETS = SuggestionProviders.serverOnly((server, c, builder) ->
			SuggestionContext.suggest(Stream.concat(BuiltInPreset.ids().stream(), ConfigFolder.PRESETS.names().stream()), builder));
	private static final SuggestionProvider<CommandSourceStack> USER_PRESETS = SuggestionProviders.serverOnly((server, c, builder) ->
			SuggestionContext.suggest(ConfigFolder.PRESETS.names(), builder));
	private static final SuggestionProvider<CommandSourceStack> EXPORTS = SuggestionProviders.serverOnly((server, c, builder) ->
			SuggestionContext.suggest(ConfigFolder.EXPORTS.names(), builder));

	private PresetCommand() { }

	static LiteralArgumentBuilder<CommandSourceStack> preset() {
		return Commands.literal("preset")
				.then(Commands.literal("list").executes(c -> list(c.getSource())))
				.then(op(Commands.literal("apply")).then(name(ALL_PRESETS).executes(c -> apply(c.getSource(), name(c)))))
				.then(op(Commands.literal("save")).then(name(USER_PRESETS).executes(c -> save(c.getSource(), name(c)))))
				.then(op(Commands.literal("delete")).then(name(USER_PRESETS).executes(c -> delete(c.getSource(), name(c)))));
	}

	static LiteralArgumentBuilder<CommandSourceStack> export() {
		return Commands.literal("export")
				.then(Commands.literal("string").executes(c -> exportString(c.getSource())))
				.then(op(Commands.literal("file")).then(name(EXPORTS).executes(c -> exportFile(c.getSource(), name(c)))));
	}

	static LiteralArgumentBuilder<CommandSourceStack> importConfig() {
		return op(Commands.literal("import"))
				.then(Commands.literal("string").then(Commands.argument(TEXT, StringArgument.greedyString())
						.executes(c -> importString(c.getSource(), StringArgument.getString(c, TEXT)))))
				.then(Commands.literal("file").then(name(EXPORTS).executes(c -> importFile(c.getSource(), name(c)))));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> op(LiteralArgumentBuilder<CommandSourceStack> node) {
		return node.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, String> name(SuggestionProvider<CommandSourceStack> suggestions) {
		return Commands.argument(NAME, StringArgument.word()).suggests(suggestions);
	}

	private static String name(CommandContext<CommandSourceStack> context) {
		return ConfigFolder.normalize(StringArgument.getString(context, NAME));
	}

	// --- presets ---

	private static int list(CommandSourceStack source) {
		List<String> saved = ConfigFolder.PRESETS.names();
		source.sendSuccess(() -> Messages.tr("preset.list.built_in", "Built-in presets: %s", String.join(", ", BuiltInPreset.ids())), false);
		source.sendSuccess(() -> saved.isEmpty()
				? Messages.tr("preset.list.none_saved", "No saved presets. Save one with /enchconfig preset save <name>.")
				: Messages.tr("preset.list.saved", "Saved presets: %s", String.join(", ", saved)), false);
		return BuiltInPreset.values().length + saved.size();
	}

	private static int apply(CommandSourceStack source, String name) {
		BuiltInPreset builtIn = BuiltInPreset.byId(name);
		ConfigData preset;
		if (builtIn != null) {
			preset = builtIn.build(DataPackDefaults.all());
		} else {
			try {
				preset = ConfigFolder.PRESETS.load(name);
			} catch (IOException | IllegalArgumentException e) {
				return fail(source, Messages.tr("preset.not_found", "No usable preset '%s': %s", name, e.getMessage()));
			}
		}
		return replace(source, preset, Messages.tr("preset.applied", "Applied preset %s.", name));
	}

	private static int save(CommandSourceStack source, String name) {
		if (!ConfigFolder.isValidName(name)) {
			return fail(source, invalidName(name));
		}
		if (BuiltInPreset.byId(name) != null) {
			return fail(source, Messages.tr("preset.built_in_name", "'%s' is a built-in preset; choose another name.", name));
		}
		try {
			ConfigFolder.PRESETS.save(name, ConfigManager.get().withoutDefaultEntries(DataPackDefaults.all()));
		} catch (IOException e) {
			EnchantmentConfig.LOGGER.warn("Could not save preset {}", name, e);
			return fail(source, Messages.tr("file.write_failed", "Could not write the file: %s", e.getMessage()));
		}
		ConfigSync.resync();
		source.sendSuccess(() -> Messages.tr("preset.saved", "Saved the current settings as preset %s (%s).", name,
				ConfigFolder.PRESETS.path(name).toString()), true);
		return 1;
	}

	private static int delete(CommandSourceStack source, String name) {
		try {
			if (!ConfigFolder.isValidName(name) || !ConfigFolder.PRESETS.delete(name)) {
				return fail(source, Messages.tr("preset.no_saved", "There is no saved preset '%s'.", name));
			}
		} catch (IOException e) {
			EnchantmentConfig.LOGGER.warn("Could not delete preset {}", name, e);
			return fail(source, Messages.tr("file.write_failed", "Could not write the file: %s", e.getMessage()));
		}
		ConfigSync.resync();
		source.sendSuccess(() -> Messages.tr("preset.deleted", "Deleted preset %s.", name), true);
		return 1;
	}

	// --- sharing ---

	private static int exportString(CommandSourceStack source) {
		String text = ConfigCodec.toShareString(ConfigManager.get().withoutDefaultEntries(DataPackDefaults.all()));
		if (source.isPlayer()) {
			Component button = Messages.tr("export.copy", "[Click to copy]").withStyle(style -> style
					.withColor(ChatFormatting.GREEN)
					.withClickEvent(new ClickEvent.CopyToClipboard(text))
					.withHoverEvent(new HoverEvent.ShowText(Messages.tr("export.copy.hover", "Copy the config string to the clipboard"))));
			source.sendSuccess(() -> Messages.tr("export.string", "Config string (%s characters): %s", text.length(), button), false);
		} else {
			source.sendSuccess(() -> Component.literal(text), false);
		}
		return 1;
	}

	private static int exportFile(CommandSourceStack source, String name) {
		if (!ConfigFolder.isValidName(name)) {
			return fail(source, invalidName(name));
		}
		try {
			ConfigFolder.EXPORTS.save(name, ConfigManager.get());
		} catch (IOException e) {
			EnchantmentConfig.LOGGER.warn("Could not export config to {}", name, e);
			return fail(source, Messages.tr("file.write_failed", "Could not write the file: %s", e.getMessage()));
		}
		source.sendSuccess(() -> Messages.tr("export.file", "Exported the config to %s", ConfigFolder.EXPORTS.path(name).toString()), true);
		return 1;
	}

	private static int importString(CommandSourceStack source, String text) {
		ConfigData imported;
		try {
			imported = ConfigCodec.fromShareString(text);
		} catch (IllegalArgumentException e) {
			return fail(source, Messages.tr("import.invalid", "Could not import: %s", e.getMessage()));
		}
		return replace(source, imported, Messages.tr("import.string", "Imported the config string."));
	}

	private static int importFile(CommandSourceStack source, String name) {
		ConfigData imported;
		try {
			imported = ConfigFolder.EXPORTS.load(name);
		} catch (IOException | IllegalArgumentException e) {
			return fail(source, Messages.tr("import.invalid", "Could not import: %s", e.getMessage()));
		}
		return replace(source, imported, Messages.tr("import.file", "Imported %s.", ConfigFolder.EXPORTS.path(name).toString()));
	}

	// --- helpers ---

	/** Replaces the whole config (missing enchantments get their data pack values), then reports and reloads. */
	private static int replace(CommandSourceStack source, ConfigData incoming, Component done) {
		ConfigData filled = incoming.withDefaultEntries(DataPackDefaults.all());
		if (!EnchConfigCommand.save(source, config -> filled)) {
			return 0;
		}
		source.sendSuccess(() -> done.copy().append(" ").append(Messages.tr("replaced.timing",
				"Max level and weight changes take effect after a restart; everything else applies now.")), true);
		sendWarnings(source, filled);
		EnchConfigCommand.reloadDataPacks(source);
		return 1;
	}

	static void sendWarnings(CommandSourceStack source, ConfigData config) {
		List<BalanceWarnings.Warning> warnings = BalanceWarnings.check(config, PresetCommand::defaultMaxLevel);
		for (BalanceWarnings.Warning warning : warnings) {
			source.sendSuccess(() -> Messages.tr("warning", "Balance warning: %s", warning.message()).withStyle(ChatFormatting.GOLD), false);
		}
	}

	private static Integer defaultMaxLevel(Identifier id) {
		EnchantmentSettings defaults = DataPackDefaults.get(id);
		return defaults == null ? null : defaults.maxLevel();
	}

	private static Component invalidName(String name) {
		return Messages.tr("file.invalid_name", "'%s' is not a valid name: use 1 to %s characters a-z, 0-9, _ or -.", name, ConfigFolder.MAX_NAME_LENGTH);
	}

	private static int fail(CommandSourceStack source, Component message) {
		source.sendFailure(message);
		return 0;
	}
}
