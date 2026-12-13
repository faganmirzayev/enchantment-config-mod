package net.fagan.enchantmentconfig.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.config.AnvilSettings;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantingTableSettings;
import net.fagan.enchantmentconfig.config.ExistingItemPolicy;
import net.fagan.enchantmentconfig.config.GrindstoneSettings;

/**
 * The global-section branches of {@code /enchconfig get|set}: {@code anvil}, {@code grindstone},
 * {@code enchanting_table}, {@code existing_items}, and (from {@link AcquisitionOptions})
 * {@code villager_trades}, {@code loot} and {@code mob_equipment}. Every one of these settings is
 * read when it is used (the anvil or grindstone computing its result, the table rolling or charging,
 * the once-a-second item scan, a trade, loot or mob being rolled), so changes apply immediately.
 */
final class GlobalSettingsCommand {
	static final String VALUE = "value";
	private static final String ANVIL = "anvil";
	private static final String GRINDSTONE = "grindstone";
	private static final String ENCHANTING_TABLE = "enchanting_table";
	private static final String EXISTING_ITEMS = "existing_items";
	private static final List<String> SECTIONS = List.of(ANVIL, GRINDSTONE, ENCHANTING_TABLE, EXISTING_ITEMS,
			AcquisitionOptions.VILLAGER_TRADES, AcquisitionOptions.LOOT, AcquisitionOptions.MOB_EQUIPMENT);

	/**
	 * One configurable value: where it lives, how to parse it, and how to read and replace it.
	 * {@code suggestions} completes a string argument; null uses the argument type's own.
	 */
	record Option(String section, String key, ArgumentType<?> argument, @Nullable SuggestionProvider<CommandSourceStack> suggestions,
			Function<ConfigData, Object> read, BiFunction<ConfigData, CommandContext<CommandSourceStack>, ConfigData> write) { }

	private static final List<Option> OPTIONS = options();

	private static List<Option> options() {
		List<Option> options = new ArrayList<>(List.of(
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
					(g, c) -> g.withTransferToBook(BooleanArgument.getBool(c, VALUE)))));

		for (int i = 0; i < EnchantingTableSettings.SLOTS; i++) {
			int slot = i;
			options.add(table("lapis_cost_" + (slot + 1), IntegerArgument.integer(EnchantingTableSettings.MIN_LAPIS, EnchantingTableSettings.MAX_LAPIS),
					t -> t.lapisCost(slot), (t, c) -> t.withLapisCost(slot, IntegerArgument.getInteger(c, VALUE))));
		}
		for (int i = 0; i < EnchantingTableSettings.SLOTS; i++) {
			int slot = i;
			options.add(table("level_cost_" + (slot + 1), IntegerArgument.integer(EnchantingTableSettings.MIN_LEVELS, EnchantingTableSettings.MAX_LEVELS),
					t -> t.levelCost(slot), (t, c) -> t.withLevelCost(slot, IntegerArgument.getInteger(c, VALUE))));
		}
		options.add(table("bookshelf_multiplier", multiplier(), EnchantingTableSettings::bookshelfMultiplier,
				(t, c) -> t.withBookshelfMultiplier(DoubleArgument.getDouble(c, VALUE))));
		options.add(table("bookshelf_cap", IntegerArgument.integer(0, EnchantingTableSettings.MAX_BOOKSHELF_CAP), EnchantingTableSettings::bookshelfCap,
				(t, c) -> t.withBookshelfCap(IntegerArgument.getInteger(c, VALUE))));
		options.add(table("min_enchantments", IntegerArgument.integer(EnchantingTableSettings.MIN_ENCHANTMENTS, EnchantingTableSettings.MAX_ENCHANTMENTS),
				EnchantingTableSettings::minEnchantments, (t, c) -> t.withMinEnchantments(IntegerArgument.getInteger(c, VALUE))));
		options.add(table("max_enchantments", IntegerArgument.integer(0, EnchantingTableSettings.MAX_ENCHANTMENTS),
				EnchantingTableSettings::maxEnchantments, (t, c) -> t.withMaxEnchantments(IntegerArgument.getInteger(c, VALUE))));
		options.add(table("show_all_enchantments", BooleanArgument.bool(), EnchantingTableSettings::showAllEnchantments,
				(t, c) -> t.withShowAllEnchantments(BooleanArgument.getBool(c, VALUE))));

		options.add(new Option(EXISTING_ITEMS, "policy", StringArgument.word(),
				SuggestionProviders.serverOnly((server, c, builder) -> SuggestionContext.suggest(Arrays.stream(ExistingItemPolicy.values()).map(ExistingItemPolicy::id), builder)),
				ConfigData::existingItems, (config, c) -> config.withExistingItems(policy(StringArgument.getString(c, VALUE)))));
		options.addAll(AcquisitionOptions.options());
		return List.copyOf(options);
	}

	private GlobalSettingsCommand() { }

	/** Adds {@code anvil [key]} and {@code grindstone [key]} to the {@code get} node. */
	static void addGet(LiteralArgumentBuilder<CommandSourceStack> get) {
		for (String section : SECTIONS) {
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
		for (String section : SECTIONS) {
			LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal(section);
			for (Option option : OPTIONS) {
				if (option.section.equals(section)) {
					RequiredArgumentBuilder<CommandSourceStack, ?> argument = Commands.argument(VALUE, option.argument);
					if (option.suggestions != null) {
						argument.suggests(option.suggestions);
					}
					node.then(Commands.literal(option.key).then(argument.executes(c -> change(c, option))));
				}
			}
			set.then(node);
		}
	}

	/** One line per section for {@code /enchconfig list}. */
	static List<String> summaryLines(ConfigData config) {
		return SECTIONS.stream().map(section -> sectionLine(config, section)).toList();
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
		source.sendSuccess(() -> Messages.tr("set", "Set %s = %s (%s)", option.section + "." + option.key, String.valueOf(value),
				Setting.Timing.IMMEDIATE.description()), true);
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

	static ArgumentType<Double> multiplier() {
		return DoubleArgument.doubleArg(AnvilSettings.MIN_MULTIPLIER, AnvilSettings.MAX_MULTIPLIER);
	}

	private static ExistingItemPolicy policy(String id) {
		ExistingItemPolicy policy = ExistingItemPolicy.byId(id);
		if (policy == null) {
			throw new IllegalArgumentException("existing_items policy must be leave, clamp or strip, not '" + id + "'");
		}
		return policy;
	}

	private static Option table(String key, ArgumentType<?> argument, Function<EnchantingTableSettings, Object> read,
			BiFunction<EnchantingTableSettings, CommandContext<CommandSourceStack>, EnchantingTableSettings> write) {
		return new Option(ENCHANTING_TABLE, key, argument, null, c -> read.apply(c.enchantingTable()),
				(c, ctx) -> c.withEnchantingTable(write.apply(c.enchantingTable(), ctx)));
	}

	private static Option anvil(String key, ArgumentType<?> argument, Function<AnvilSettings, Object> read,
			BiFunction<AnvilSettings, CommandContext<CommandSourceStack>, AnvilSettings> write) {
		return new Option(ANVIL, key, argument, null, c -> read.apply(c.anvil()), (c, ctx) -> c.withAnvil(write.apply(c.anvil(), ctx)));
	}

	private static Option grindstone(String key, ArgumentType<?> argument, Function<GrindstoneSettings, Object> read,
			BiFunction<GrindstoneSettings, CommandContext<CommandSourceStack>, GrindstoneSettings> write) {
		return new Option(GRINDSTONE, key, argument, null, c -> read.apply(c.grindstone()), (c, ctx) -> c.withGrindstone(write.apply(c.grindstone(), ctx)));
	}
}
