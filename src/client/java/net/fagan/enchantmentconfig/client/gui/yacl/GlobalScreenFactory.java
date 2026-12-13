package net.fagan.enchantmentconfig.client.gui.yacl;

import java.util.Locale;
import java.util.function.Function;

import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.EnumControllerBuilder;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.client.gui.ConfigCommandSender;
import net.fagan.enchantmentconfig.config.AnvilSettings;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.EnchantingTableSettings;
import net.fagan.enchantmentconfig.config.ExistingItemPolicy;
import net.fagan.enchantmentconfig.config.LootCategory;
import net.fagan.enchantmentconfig.config.MobEquipmentSettings;
import net.fagan.enchantmentconfig.config.TradeSettings;

/**
 * The YACL screen for the global sections, one tab each, mirroring the {@code /enchconfig set
 * <section> <key>} commands. Defaults are the vanilla values ({@link ConfigData#EMPTY}). YACL's
 * "Reset" button resets every option on the open screen; Save then sends the changes.
 * Enchantability stays command-only: it is keyed by arbitrary item tags and items.
 */
public final class GlobalScreenFactory {
	private static final double MULTIPLIER_MIN = AnvilSettings.MIN_MULTIPLIER;
	private static final double MULTIPLIER_MAX = AnvilSettings.MAX_MULTIPLIER;

	private GlobalScreenFactory() { }

	public static Screen create(Screen parent) {
		return YaclOptions.liveScreen(GlobalScreenFactory::builder, parent);
	}

	private static YetAnotherConfigLib.Builder builder() {
		ConfigCategory.Builder general = category("General")
				.option(bool("global", "no_conflicts", "No conflicts", "Every enchantment can be combined with every other.", ConfigData::noConflicts))
				.option(existingItems());

		ConfigCategory.Builder anvil = category("Anvil")
				.option(bool("anvil", "too_expensive_enabled", "\"Too expensive\" limit", "When off, the anvil never says \"Too Expensive!\".", c -> c.anvil().tooExpensiveEnabled()))
				.option(integer("anvil", "too_expensive_cap", "Too expensive cap", "Level cost at which the anvil says \"Too Expensive!\".",
						AnvilSettings.MIN_CAP, AnvilSettings.MAX_CAP, c -> c.anvil().tooExpensiveCap()))
				.option(decimal("anvil", "prior_work_penalty_multiplier", "Prior work penalty multiplier", "Scales the extra cost an item gains each time it is worked in an anvil.", c -> c.anvil().priorWorkPenaltyMultiplier()))
				.option(decimal("anvil", "book_cost_multiplier", "Book cost multiplier", "Scales the cost of applying enchanted books.", c -> c.anvil().bookCostMultiplier()))
				.option(decimal("anvil", "item_cost_multiplier", "Item cost multiplier", "Scales the cost of combining two enchanted items.", c -> c.anvil().itemCostMultiplier()))
				.option(bool("anvil", "same_level_upgrade", "Same level upgrade", "Combining two equal levels gives the next level (vanilla: on).", c -> c.anvil().sameLevelUpgrade()));

		ConfigCategory.Builder grindstone = category("Grindstone")
				.option(decimal("grindstone", "xp_refund_multiplier", "XP refund multiplier", "Scales the experience dropped when enchantments are ground off (0 = none).", c -> c.grindstone().xpRefundMultiplier()))
				.option(bool("grindstone", "transfer_to_book", "Transfer to book", "An enchanted item plus a plain book moves the enchantments onto the book.", c -> c.grindstone().transferToBook()));

		ConfigCategory.Builder table = category("Enchanting table");
		for (int i = 0; i < EnchantingTableSettings.SLOTS; i++) {
			int slot = i;
			table.option(integer("enchanting_table", "lapis_cost_" + (slot + 1), "Lapis cost, slot " + (slot + 1), "Lapis lazuli this slot consumes.",
					EnchantingTableSettings.MIN_LAPIS, EnchantingTableSettings.MAX_LAPIS, c -> c.enchantingTable().lapisCost(slot)));
		}
		for (int i = 0; i < EnchantingTableSettings.SLOTS; i++) {
			int slot = i;
			table.option(integer("enchanting_table", "level_cost_" + (slot + 1), "Level cost, slot " + (slot + 1), "Experience levels this slot charges. The slot's displayed level requirement still applies.",
					EnchantingTableSettings.MIN_LEVELS, EnchantingTableSettings.MAX_LEVELS, c -> c.enchantingTable().levelCost(slot)));
		}
		table.option(decimal("enchanting_table", "bookshelf_multiplier", "Bookshelf multiplier", "Scales the number of bookshelves the table counts.", c -> c.enchantingTable().bookshelfMultiplier()))
				.option(integer("enchanting_table", "bookshelf_cap", "Bookshelf cap", "The most bookshelves that count, after the multiplier.", 0, EnchantingTableSettings.MAX_BOOKSHELF_CAP, c -> c.enchantingTable().bookshelfCap()))
				.option(integer("enchanting_table", "min_enchantments", "Min enchantments", "The fewest enchantments a table roll gives, if enough compatible ones exist.",
						EnchantingTableSettings.MIN_ENCHANTMENTS, EnchantingTableSettings.MAX_ENCHANTMENTS, c -> c.enchantingTable().minEnchantments()))
				.option(integer("enchanting_table", "max_enchantments", "Max enchantments", "The most enchantments a table roll gives (0 = no limit).",
						0, EnchantingTableSettings.MAX_ENCHANTMENTS, c -> c.enchantingTable().maxEnchantments()))
				.option(bool("enchanting_table", "show_all_enchantments", "Show all enchantments", "Players with the mod see every enchantment a slot will give, not just one clue.", c -> c.enchantingTable().showAllEnchantments()));

		ConfigCategory.Builder trades = category("Villager trades")
				.option(decimal("villager_trades", "book_price_multiplier", "Book price multiplier", "Scales the emerald price of enchanted book trades, from any profession or mod.", c -> c.villagerTrades().bookPriceMultiplier()))
				.option(integer("villager_trades", "book_min_price", "Book min price", "Lowest emerald price of an enchanted book.", TradeSettings.MIN_PRICE, TradeSettings.MAX_PRICE, c -> c.villagerTrades().bookMinPrice()))
				.option(integer("villager_trades", "book_max_price", "Book max price", "Highest emerald price of an enchanted book.", TradeSettings.MIN_PRICE, TradeSettings.MAX_PRICE, c -> c.villagerTrades().bookMaxPrice()));

		ConfigCategory.Builder loot = category("Loot");
		for (LootCategory category : LootCategory.values()) {
			String label = lootName(category);
			loot.option(decimal("loot", category.id() + ".enchant_chance", label + ": enchant chance",
					"Chance (0 to 1) that " + label.toLowerCase(Locale.ROOT) + " loot gets enchanted at all; otherwise it stays plain.", 0.0, 1.0, c -> c.loot().get(category).enchantChance()));
			loot.option(decimal("loot", category.id() + ".level_multiplier", label + ": level multiplier",
					"Scales the enchantment level of " + label.toLowerCase(Locale.ROOT) + " loot. Raised power stops at 60.", MULTIPLIER_MIN, MULTIPLIER_MAX, c -> c.loot().get(category).levelMultiplier()));
		}

		ConfigCategory.Builder mobs = category("Mob equipment")
				.option(decimal("mob_equipment", "weapon_chance", "Weapon chance", "Chance (0 to 1) that a spawned mob's main-hand item is enchanted.", 0.0, 1.0, c -> c.mobEquipment().weaponChance()))
				.option(decimal("mob_equipment", "armor_chance", "Armor chance", "Chance (0 to 1) for each armor piece of a spawned mob.", 0.0, 1.0, c -> c.mobEquipment().armorChance()))
				.option(bool("mob_equipment", "scale_with_difficulty", "Scale with difficulty", "Scale chance and power by the regional difficulty, as in vanilla.", c -> c.mobEquipment().scaleWithDifficulty()))
				.option(integer("mob_equipment", "min_power", "Min power", "Lowest enchanting power for mob gear, like an enchanting table level.", MobEquipmentSettings.MIN_POWER, MobEquipmentSettings.MAX_POWER, c -> c.mobEquipment().minPower()))
				.option(integer("mob_equipment", "max_power", "Max power", "Highest enchanting power for mob gear.", MobEquipmentSettings.MIN_POWER, MobEquipmentSettings.MAX_POWER, c -> c.mobEquipment().maxPower()));

		return YetAnotherConfigLib.createBuilder()
				.title(Component.literal("Enchantment Config: global settings"))
				.category(general.build())
				.category(anvil.build())
				.category(grindstone.build())
				.category(table.build())
				.category(trades.build())
				.category(loot.build())
				.category(mobs.build());
	}

	private static ConfigCategory.Builder category(String name) {
		return ConfigCategory.createBuilder().name(Component.literal(name));
	}

	private static Option<Boolean> bool(String section, String key, String name, String what, Function<ConfigData, Boolean> read) {
		return YaclOptions.bool(name, YaclOptions.describe(what, read.apply(ConfigData.EMPTY), read.apply(ClientSyncedConfig.get())),
				read.apply(ConfigData.EMPTY), () -> read.apply(ClientSyncedConfig.get()), v -> ConfigCommandSender.setGlobal(section, key, v));
	}

	private static Option<Integer> integer(String section, String key, String name, String what, int min, int max, Function<ConfigData, Integer> read) {
		return YaclOptions.integer(name, YaclOptions.describe(what, read.apply(ConfigData.EMPTY), read.apply(ClientSyncedConfig.get())),
				min, max, read.apply(ConfigData.EMPTY), () -> read.apply(ClientSyncedConfig.get()), v -> ConfigCommandSender.setGlobal(section, key, v));
	}

	private static Option<Double> decimal(String section, String key, String name, String what, Function<ConfigData, Double> read) {
		return decimal(section, key, name, what, MULTIPLIER_MIN, MULTIPLIER_MAX, read);
	}

	private static Option<Double> decimal(String section, String key, String name, String what, double min, double max, Function<ConfigData, Double> read) {
		return YaclOptions.decimal(name, YaclOptions.describe(what, read.apply(ConfigData.EMPTY), read.apply(ClientSyncedConfig.get())),
				min, max, read.apply(ConfigData.EMPTY), () -> read.apply(ClientSyncedConfig.get()), v -> ConfigCommandSender.setGlobal(section, key, v));
	}

	private static Option<ExistingItemPolicy> existingItems() {
		ExistingItemPolicy current = ClientSyncedConfig.get().existingItems();
		return Option.<ExistingItemPolicy>createBuilder()
				.name(Component.literal("Existing items"))
				.description(YaclOptions.describe("What happens to items that already carry a disabled or over-max enchantment: "
						+ "leave them, clamp them to the new rules, or strip the enchantment.", ExistingItemPolicy.VANILLA, current))
				.binding(YaclOptions.binding(ExistingItemPolicy.VANILLA, () -> ClientSyncedConfig.get().existingItems(),
						v -> ConfigCommandSender.setGlobal("existing_items", "policy", v.id())))
				.controller(option -> EnumControllerBuilder.create(option).enumClass(ExistingItemPolicy.class)
						.formatValue(policy -> Component.literal(policy.id())))
				.available(ConfigCommandSender.canEdit())
				.build();
	}

	private static String lootName(LootCategory category) {
		return switch (category) {
			case CHESTS -> "Chests";
			case FISHING -> "Fishing";
			case MOB_DROPS -> "Mob drops";
			case OTHER -> "Other";
		};
	}
}
