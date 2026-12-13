package net.fagan.enchantmentconfig.command;

import java.util.List;
import java.util.function.Function;

import net.minecraft.network.chat.Component;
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
	TRADE_MAX_LEVEL("trade_max_level", Timing.IMMEDIATE, s -> s.tradeMaxLevel() == null
			? Messages.tr("value.max_level", "(max level)") : Component.literal(s.tradeMaxLevel().toString())),
	SOURCE_VILLAGER_TRADES("sources.villager_trades", Timing.IMMEDIATE, s -> String.valueOf(s.sources().villagerTrades())),
	SOURCE_LOOT("sources.loot", Timing.IMMEDIATE, s -> String.valueOf(s.sources().loot())),
	SOURCE_MOB_EQUIPMENT("sources.mob_equipment", Timing.IMMEDIATE, s -> String.valueOf(s.sources().mobEquipment()));

	/** When a changed value takes effect, as observed in testing. */
	enum Timing {
		IMMEDIATE("immediate", "applies immediately"),
		DATA_RELOAD("data_reload", "applied by reloading data packs"),
		RESTART("restart", "saved; takes effect after the world/server is restarted");

		private final String key;
		private final String fallback;

		Timing(String key, String fallback) {
			this.key = key;
			this.fallback = fallback;
		}

		Component description() {
			return Messages.tr("timing." + key, fallback);
		}
	}

	final String id;
	final Timing timing;
	private final Function<EnchantmentSettings, Object> formatter;

	Setting(String id, Timing timing, Function<EnchantmentSettings, Object> formatter) {
		this.id = id;
		this.timing = timing;
		this.formatter = formatter;
	}

	/** The value as shown in replies; placeholders such as "(data pack value)" are translated. */
	Component format(EnchantmentSettings settings) {
		Object value = formatter.apply(settings);
		return value instanceof Component component ? component : Component.literal(String.valueOf(value));
	}

	private static Object orDataPack(Integer value) {
		return value == null ? Messages.tr("value.data_pack", "(data pack value)") : value.toString();
	}

	private static String ids(List<Identifier> ids) {
		return ids.isEmpty() ? "[]" : ids.toString();
	}
}
