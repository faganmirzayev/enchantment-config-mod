package net.fagan.enchantmentconfig.command;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;

import net.fagan.enchantmentconfig.config.AnvilSettings;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.GrindstoneSettings;

/**
 * The {@code anvil} and {@code grindstone} branches of {@code /enchconfig get|set}. Every one of these
 * settings is read when the anvil or grindstone computes its result, so changes apply immediately.
 */
final class GlobalSettingsCommand {
	private static final String VALUE = "value";
	private static final String ANVIL = "anvil";
	private static final String GRINDSTONE = "grindstone";

	/** One configurable value: where it lives, how to parse it, and how to read and replace it. */
	private record Option(String section, String key, ArgumentType<?> argument,
			Function<ConfigData, Object> read, BiFunction<ConfigData, CommandContext<CommandSourceStack>, ConfigData> write) { }

	private static final List<Option> OPTIONS = List.of(
			anvil("too_expensive_enabled", BooleanArgument.bool(), AnvilSettings::tooExpensiveEnabled,
					(a, c) -> a.withTooExpensiveEnabled(BooleanArgument.getBool(c, VALUE))),
			anvil("too_expensive_cap", IntegerArgument.integer(AnvilSettings.MIN_CAP, AnvilSettings.MAX_CAP), AnvilSettings::tooExpensiveCap,
					(a, c) -> a.withTooExpensiveCap(IntegerArgument.getInteger(c, VALUE))),
			anvil("prior_work_penalty_multiplier", multiplier(), AnvilSettings::priorWorkPenaltyMultiplier,
					(a, c) -> a.withPriorWorkPenaltyMultiplier(DoubleArgument.getDouble(c, VALUE))),
			anvil("book_cost_multiplier", multiplier(), AnvilSettings::bookCostMultiplier,
					(a, c) -> a.withBookCostMultiplier(DoubleArgument.getDouble(c, VALUE))),
			anvil("item_cost_multiplier", multiplier(), AnvilSettings::itemCostMultiplier,
					(a, c) -> a.withItemCostMultiplier(DoubleArgument.getDouble(c, VALUE))),
			anvil("same_level_upgrade", BooleanArgument.bool(), AnvilSettings::sameLevelUpgrade,
					(a, c) -> a.withSameLevelUpgrade(BooleanArgument.getBool(c, VALUE))),
			grindstone("xp_refund_multiplier", multiplier(), GrindstoneSettings::xpRefundMultiplier,
					(g, c) -> g.withXpRefundMultiplier(DoubleArgument.getDouble(c, VALUE))),
			grindstone("transfer_to_book", BooleanArgument.bool(), GrindstoneSettings::transferToBook,
					(g, c) -> g.withTransferToBook(BooleanArgument.getBool(c, VALUE))));

	private GlobalSettingsCommand() { }

	/** Adds {@code anvil [key]} and {@code grindstone [key]} to the {@code get} node. */
	static void addGet(LiteralArgumentBuilder<CommandSourceStack> get) {
		for (String section : List.of(ANVIL, GRINDSTONE)) {
			LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal(section).executes(c -> showSection(c.getSource(), section));
			for (Option option : OPTIONS) {
				if (option.section.equals(section)) {
					node.then(Commands.literal(option.key).executes(c -> show(c.getSource(), option)));
				}
			}
			get.then(node);
		}
	}

	/** Adds {@code anvil <key> <value>} and {@code grindstone <key> <value>} to the {@code set} node. */
	static void addSet(LiteralArgumentBuilder<CommandSourceStack> set) {
		for (String section : List.of(ANVIL, GRINDSTONE)) {
			LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal(section);
			for (Option option : OPTIONS) {
				if (option.section.equals(section)) {
					node.then(Commands.literal(option.key).then(Commands.argument(VALUE, option.argument).executes(c -> change(c, option))));
				}
			}
			set.then(node);
		}
	}

	/** One line per section for {@code /enchconfig list}. */
	static List<String> summaryLines(ConfigData config) {
		return List.of(sectionLine(config, ANVIL), sectionLine(config, GRINDSTONE));
	}

	private static int showSection(CommandSourceStack source, String section) {
		source.sendSuccess(() -> Component.literal(sectionLine(ConfigManager.get(), section)), false);
		return 1;
	}

	private static int show(CommandSourceStack source, Option option) {
		Object value = option.read.apply(ConfigManager.get());
		source.sendSuccess(() -> Component.literal(option.section + "." + option.key + " = " + value), false);
		return 1;
	}

	private static int change(CommandContext<CommandSourceStack> context, Option option) {
		CommandSourceStack source = context.getSource();
		if (!EnchConfigCommand.save(source, config -> option.write.apply(config, context))) {
			return 0;
		}
		Object value = option.read.apply(ConfigManager.get());
		source.sendSuccess(() -> Component.literal("Set " + option.section + "." + option.key + " = " + value
				+ " (" + Setting.Timing.IMMEDIATE.description + ")"), true);
		return 1;
	}

	private static String sectionLine(ConfigData config, String section) {
		StringBuilder line = new StringBuilder(section).append(":");
		for (Option option : OPTIONS) {
			if (option.section.equals(section)) {
				line.append(' ').append(option.key).append('=').append(option.read.apply(config));
			}
		}
		return line.toString();
	}

	private static ArgumentType<Double> multiplier() {
		return DoubleArgument.doubleArg(AnvilSettings.MIN_MULTIPLIER, AnvilSettings.MAX_MULTIPLIER);
	}

	private static Option anvil(String key, ArgumentType<?> argument, Function<AnvilSettings, Object> read,
			BiFunction<AnvilSettings, CommandContext<CommandSourceStack>, AnvilSettings> write) {
		return new Option(ANVIL, key, argument, c -> read.apply(c.anvil()), (c, ctx) -> c.withAnvil(write.apply(c.anvil(), ctx)));
	}

	private static Option grindstone(String key, ArgumentType<?> argument, Function<GrindstoneSettings, Object> read,
			BiFunction<GrindstoneSettings, CommandContext<CommandSourceStack>, GrindstoneSettings> write) {
		return new Option(GRINDSTONE, key, argument, c -> read.apply(c.grindstone()), (c, ctx) -> c.withGrindstone(write.apply(c.grindstone(), ctx)));
	}
}
