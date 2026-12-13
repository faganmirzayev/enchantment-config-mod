package net.fagan.enchantmentconfig.command;

import java.util.Objects;
import java.util.function.UnaryOperator;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantable;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.apply.EnchantabilityRules;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantabilitySettings;

/**
 * The {@code enchantability} branches of {@code /enchconfig get|set|reset}:
 * {@code enchantability item <item> <value>} and {@code enchantability material <repair tag> <value>}.
 * Item components are rebuilt when data packs load, so every edit reloads data packs.
 */
final class EnchantabilityCommand {
	private static final String SECTION = "enchantability";
	private static final String ITEM = "item";
	private static final String MATERIAL = "material";
	private static final String VALUE = "value";

	/** Suggests the repair tags of all loaded items: the materials an entry can name. */
	private static final SuggestionProvider<CommandSourceStack> MATERIALS = SuggestionProviders.serverOnly((server, context, builder) -> SuggestionContext.suggestResource(
			BuiltInRegistries.ITEM.stream().map(EnchantabilityRules::repairTag).filter(Objects::nonNull).distinct(), builder));

	private EnchantabilityCommand() { }

	static void addGet(LiteralArgumentBuilder<CommandSourceStack> get) {
		get.then(Commands.literal(SECTION).executes(c -> list(c.getSource()))
				.then(Commands.literal(ITEM).then(itemArgument().executes(c -> showItem(c.getSource(), item(c)))))
				.then(Commands.literal(MATERIAL).then(materialArgument().executes(c -> showMaterial(c.getSource(), IdentifierArgument.getId(c, MATERIAL))))));
	}

	static void addSet(LiteralArgumentBuilder<CommandSourceStack> set) {
		set.then(Commands.literal(SECTION)
				.then(Commands.literal(ITEM).then(itemArgument().then(valueArgument().executes(c -> {
					Identifier id = item(c).key().identifier();
					int value = IntegerArgument.getInteger(c, VALUE);
					return change(c, Messages.tr("enchantability.item_set", "item %s = %s", id.toString(), value), e -> e.withItem(id, value));
				}))))
				.then(Commands.literal(MATERIAL).then(materialArgument().then(valueArgument().executes(c -> {
					Identifier tag = IdentifierArgument.getId(c, MATERIAL);
					int value = IntegerArgument.getInteger(c, VALUE);
					return change(c, Messages.tr("enchantability.material_set", "material #%s = %s", tag.toString(), value), e -> e.withMaterial(tag, value));
				})))));
	}

	static void addReset(LiteralArgumentBuilder<CommandSourceStack> reset) {
		reset.then(Commands.literal(SECTION)
				.executes(c -> change(c, Messages.tr("enchantability.cleared", "cleared every override"), e -> EnchantabilitySettings.VANILLA))
				.then(Commands.literal(ITEM).then(itemArgument().executes(c -> {
					Identifier id = item(c).key().identifier();
					return change(c, Messages.tr("enchantability.item_reset", "item %s reset", id.toString()), e -> e.withItem(id, null));
				})))
				.then(Commands.literal(MATERIAL).then(materialArgument().executes(c -> {
					Identifier tag = IdentifierArgument.getId(c, MATERIAL);
					return change(c, Messages.tr("enchantability.material_reset", "material #%s reset", tag.toString()), e -> e.withMaterial(tag, null));
				}))));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, ?> itemArgument() {
		return Commands.argument(ITEM, ResourceArgument.resource(Registries.ITEM));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, ?> materialArgument() {
		return Commands.argument(MATERIAL, IdentifierArgument.id()).suggests(MATERIALS);
	}

	private static RequiredArgumentBuilder<CommandSourceStack, ?> valueArgument() {
		return Commands.argument(VALUE, IntegerArgument.integer(EnchantabilitySettings.MIN_VALUE, EnchantabilitySettings.MAX_VALUE));
	}

	private static Holder.Reference<Item> item(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		return ResourceArgument.getResource(context, ITEM, Registries.ITEM);
	}

	private static int change(CommandContext<CommandSourceStack> context, Component what, UnaryOperator<EnchantabilitySettings> edit) {
		CommandSourceStack source = context.getSource();
		if (!EnchConfigCommand.save(source, config -> config.withEnchantability(edit.apply(config.enchantability())))) {
			return 0;
		}
		source.sendSuccess(() -> Messages.tr("enchantability.changed", "Enchantability: %s (%s)", what, Setting.Timing.DATA_RELOAD.description()), true);
		EnchConfigCommand.reloadDataPacks(source);
		return 1;
	}

	private static int list(CommandSourceStack source) {
		EnchantabilitySettings settings = ConfigManager.get().enchantability();
		source.sendSuccess(() -> summaryLine(settings), false);
		settings.materials().forEach((tag, value) -> source.sendSuccess(() -> Component.literal(" material #" + tag + " = ").append(describe(value)), false));
		settings.items().forEach((id, value) -> source.sendSuccess(() -> Component.literal(" item " + id + " = ").append(describe(value)), false));
		return settings.materials().size() + settings.items().size();
	}

	private static int showItem(CommandSourceStack source, Holder.Reference<Item> item) {
		Identifier id = item.key().identifier();
		EnchantabilitySettings settings = ConfigManager.get().enchantability();
		Identifier material = EnchantabilityRules.repairTag(item.value());
		Integer own = settings.items().get(id);
		Integer fromMaterial = material == null ? null : settings.materials().get(material);
		Enchantable now = item.value().components().get(DataComponents.ENCHANTABLE);
		Component materialText = material == null ? none() : Messages.tr("enchantability.material_override", "#%s override %s", material.toString(), orNone(fromMaterial));
		Component nowText = now == null ? Messages.tr("enchantability.not_enchantable", "not enchantable") : Component.literal(String.valueOf(now.value()));
		source.sendSuccess(() -> Messages.tr("enchantability.item", "%s: item override %s, material %s, in game now %s", id.toString(), orNone(own), materialText, nowText), false);
		return 1;
	}

	private static int showMaterial(CommandSourceStack source, Identifier tag) {
		Integer value = ConfigManager.get().enchantability().materials().get(tag);
		source.sendSuccess(() -> Component.literal("material #" + tag + " = ").append(orNone(value)), false);
		return 1;
	}

	/** One line for {@code /enchconfig list}. */
	static Component summaryLine(EnchantabilitySettings settings) {
		return Messages.tr("enchantability.summary", "enchantability: %s material and %s item override(s)", settings.materials().size(), settings.items().size());
	}

	private static Component describe(int value) {
		return value == 0 ? Messages.tr("enchantability.zero", "0 (not enchantable)") : Component.literal(String.valueOf(value));
	}

	private static Component orNone(@Nullable Integer value) {
		return value == null ? none() : describe(value);
	}

	private static Component none() {
		return Messages.tr("value.none", "(none)");
	}
}
