package net.fagan.enchantmentconfig.command;

import java.util.List;
import java.util.function.Function;

import net.minecraft.resources.Identifier;

import net.fagan.enchantmentconfig.config.EnchantmentSettings;

/**
 * The per-enchantment settings the command exposes, with how each one reaches a running game.
 * The literal names double as tab completion.
 */
enum Setting {
	ENABLED("enabled", Timing.DATA_RELOAD, s -> String.valueOf(s.enabled())),
	MAX_LEVEL("max_level", Timing.RESTART, s -> orDataPack(s.maxLevel())),
	WEIGHT("weight", Timing.RESTART, s -> orDataPack(s.weight())),
	SUPPORTED_ITEMS_ADD("supported_items_add", Timing.IMMEDIATE, s -> ids(s.supportedItemsAdd())),
	SUPPORTED_ITEMS_REMOVE("supported_items_remove", Timing.IMMEDIATE, s -> ids(s.supportedItemsRemove())),
	CONFLICTS_ADD("conflicts_add", Timing.IMMEDIATE, s -> ids(s.conflictsAdd())),
	CONFLICTS_REMOVE("conflicts_remove", Timing.IMMEDIATE, s -> ids(s.conflictsRemove())),
	TRADE_MAX_LEVEL("trade_max_level", Timing.IMMEDIATE, s -> s.tradeMaxLevel() == null ? "(max level)" : s.tradeMaxLevel().toString()),
	SOURCE_VILLAGER_TRADES("sources.villager_trades", Timing.IMMEDIATE, s -> String.valueOf(s.sources().villagerTrades())),
	SOURCE_LOOT("sources.loot", Timing.IMMEDIATE, s -> String.valueOf(s.sources().loot())),
	SOURCE_MOB_EQUIPMENT("sources.mob_equipment", Timing.IMMEDIATE, s -> String.valueOf(s.sources().mobEquipment()));

	/** When a changed value takes effect, as observed in testing. */
	enum Timing {
		IMMEDIATE("applies immediately"),
		DATA_RELOAD("applied by reloading data packs"),
		RESTART("saved; takes effect after the world/server is restarted");

		final String description;

		Timing(String description) {
			this.description = description;
		}
	}

	final String id;
	final Timing timing;
	private final Function<EnchantmentSettings, String> formatter;

	Setting(String id, Timing timing, Function<EnchantmentSettings, String> formatter) {
		this.id = id;
		this.timing = timing;
		this.formatter = formatter;
	}

	String format(EnchantmentSettings settings) {
		return formatter.apply(settings);
	}

	private static String orDataPack(Integer value) {
		return value == null ? "(data pack value)" : value.toString();
	}

	private static String ids(List<Identifier> ids) {
		return ids.isEmpty() ? "[]" : ids.toString();
	}
}
