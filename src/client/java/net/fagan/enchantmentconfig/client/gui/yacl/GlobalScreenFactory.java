package net.fagan.enchantmentconfig.client.gui.yacl;

import java.util.List;
import java.util.function.Function;

import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.LabelOption;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.EnumControllerBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.client.gui.ConfigCommandSender;
import net.fagan.enchantmentconfig.client.gui.GuiText;
import net.fagan.enchantmentconfig.client.gui.Sharing;
import net.fagan.enchantmentconfig.config.AnvilSettings;
import net.fagan.enchantmentconfig.config.BalanceWarnings;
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
 *
 * <p>Every option's name and description come from the lang keys
 * {@code enchanmentconfig.gui.option.<section>.<key>} and {@code ...<key>.desc}. The General tab
 * starts with the current balance warnings, and each option a warning concerns is marked.
 */
public final class GlobalScreenFactory {
	private static final double MULTIPLIER_MIN = AnvilSettings.MIN_MULTIPLIER;
	private static final double MULTIPLIER_MAX = AnvilSettings.MAX_MULTIPLIER;

	private GlobalScreenFactory() { }

	public static Screen create(Screen parent) {
		return YaclOptions.liveScreen(GlobalScreenFactory::builder, parent);
	}

	private static YetAnotherConfigLib.Builder builder() {
		ConfigCategory.Builder general = category("general");
		List<BalanceWarnings.Warning> warnings = Sharing.currentWarnings();
		if (!warnings.isEmpty()) {
			OptionGroup.Builder group = OptionGroup.createBuilder()
					.name(GuiText.t("warnings.count", warnings.size()).withStyle(ChatFormatting.GOLD))
					.description(OptionDescription.of(GuiText.t("warnings.description")));
			warnings.forEach(w -> group.option(LabelOption.create(w.message().copy().withStyle(ChatFormatting.GOLD))));
			general.group(group.build());
		}
		general.option(bool("global", "no_conflicts", ConfigData::noConflicts))
				.option(existingItems());

		ConfigCategory.Builder anvil = category("anvil")
				.option(bool("anvil", "too_expensive_enabled", c -> c.anvil().tooExpensiveEnabled()))
				.option(integer("anvil", "too_expensive_cap", AnvilSettings.MIN_CAP, AnvilSettings.MAX_CAP, c -> c.anvil().tooExpensiveCap()))
				.option(decimal("anvil", "prior_work_penalty_multiplier", c -> c.anvil().priorWorkPenaltyMultiplier()))
				.option(decimal("anvil", "book_cost_multiplier", c -> c.anvil().bookCostMultiplier()))
				.option(decimal("anvil", "item_cost_multiplier", c -> c.anvil().itemCostMultiplier()))
				.option(bool("anvil", "same_level_upgrade", c -> c.anvil().sameLevelUpgrade()));

		ConfigCategory.Builder grindstone = category("grindstone")
				.option(decimal("grindstone", "xp_refund_multiplier", c -> c.grindstone().xpRefundMultiplier()))
				.option(bool("grindstone", "transfer_to_book", c -> c.grindstone().transferToBook()));

		ConfigCategory.Builder table = category("enchanting_table");
		for (int i = 0; i < EnchantingTableSettings.SLOTS; i++) {
			int slot = i;
			table.option(integer("enchanting_table", "lapis_cost_" + (slot + 1), EnchantingTableSettings.MIN_LAPIS, EnchantingTableSettings.MAX_LAPIS,
					c -> c.enchantingTable().lapisCost(slot)));
		}
		for (int i = 0; i < EnchantingTableSettings.SLOTS; i++) {
			int slot = i;
			table.option(integer("enchanting_table", "level_cost_" + (slot + 1), EnchantingTableSettings.MIN_LEVELS, EnchantingTableSettings.MAX_LEVELS,
					c -> c.enchantingTable().levelCost(slot)));
		}
		table.option(decimal("enchanting_table", "bookshelf_multiplier", c -> c.enchantingTable().bookshelfMultiplier()))
				.option(integer("enchanting_table", "bookshelf_cap", 0, EnchantingTableSettings.MAX_BOOKSHELF_CAP, c -> c.enchantingTable().bookshelfCap()))
				.option(integer("enchanting_table", "min_enchantments", EnchantingTableSettings.MIN_ENCHANTMENTS, EnchantingTableSettings.MAX_ENCHANTMENTS,
						c -> c.enchantingTable().minEnchantments()))
				.option(integer("enchanting_table", "max_enchantments", 0, EnchantingTableSettings.MAX_ENCHANTMENTS, c -> c.enchantingTable().maxEnchantments()))
				.option(bool("enchanting_table", "show_all_enchantments", c -> c.enchantingTable().showAllEnchantments()));

		ConfigCategory.Builder trades = category("villager_trades")
				.option(decimal("villager_trades", "book_price_multiplier", c -> c.villagerTrades().bookPriceMultiplier()))
				.option(integer("villager_trades", "book_min_price", TradeSettings.MIN_PRICE, TradeSettings.MAX_PRICE, c -> c.villagerTrades().bookMinPrice()))
				.option(integer("villager_trades", "book_max_price", TradeSettings.MIN_PRICE, TradeSettings.MAX_PRICE, c -> c.villagerTrades().bookMaxPrice()));

		ConfigCategory.Builder loot = category("loot");
		for (LootCategory category : LootCategory.values()) {
			loot.option(lootOption(category, "enchant_chance", 0.0, 1.0, c -> c.loot().get(category).enchantChance()));
			loot.option(lootOption(category, "level_multiplier", MULTIPLIER_MIN, MULTIPLIER_MAX, c -> c.loot().get(category).levelMultiplier()));
		}

		ConfigCategory.Builder mobs = category("mob_equipment")
				.option(decimal("mob_equipment", "weapon_chance", 0.0, 1.0, c -> c.mobEquipment().weaponChance()))
				.option(decimal("mob_equipment", "armor_chance", 0.0, 1.0, c -> c.mobEquipment().armorChance()))
				.option(bool("mob_equipment", "scale_with_difficulty", c -> c.mobEquipment().scaleWithDifficulty()))
				.option(integer("mob_equipment", "min_power", MobEquipmentSettings.MIN_POWER, MobEquipmentSettings.MAX_POWER, c -> c.mobEquipment().minPower()))
				.option(integer("mob_equipment", "max_power", MobEquipmentSettings.MIN_POWER, MobEquipmentSettings.MAX_POWER, c -> c.mobEquipment().maxPower()));

		return YetAnotherConfigLib.createBuilder()
				.title(GuiText.t("global.title"))
				.category(general.build())
				.category(anvil.build())
				.category(grindstone.build())
				.category(table.build())
				.category(trades.build())
				.category(loot.build())
				.category(mobs.build());
	}

	private static ConfigCategory.Builder category(String id) {
		return ConfigCategory.createBuilder().name(GuiText.t("category." + id));
	}

	private static Component name(String section, String key) {
		return YaclOptions.name(GuiText.t("option." + section + "." + key), section + "." + key);
	}

	private static OptionDescription describe(String section, String key, Object defaultValue, Object current) {
		return YaclOptions.describe(GuiText.t("option." + section + "." + key + ".desc"), defaultValue, current, section + "." + key);
	}

	private static Option<Boolean> bool(String section, String key, Function<ConfigData, Boolean> read) {
		return YaclOptions.bool(name(section, key), describe(section, key, read.apply(ConfigData.EMPTY), read.apply(ClientSyncedConfig.get())),
				read.apply(ConfigData.EMPTY), () -> read.apply(ClientSyncedConfig.get()), v -> ConfigCommandSender.setGlobal(section, key, v));
	}

	private static Option<Integer> integer(String section, String key, int min, int max, Function<ConfigData, Integer> read) {
		return YaclOptions.integer(name(section, key), describe(section, key, read.apply(ConfigData.EMPTY), read.apply(ClientSyncedConfig.get())),
				min, max, read.apply(ConfigData.EMPTY), () -> read.apply(ClientSyncedConfig.get()), v -> ConfigCommandSender.setGlobal(section, key, v));
	}

	private static Option<Double> decimal(String section, String key, Function<ConfigData, Double> read) {
		return decimal(section, key, MULTIPLIER_MIN, MULTIPLIER_MAX, read);
	}

	private static Option<Double> decimal(String section, String key, double min, double max, Function<ConfigData, Double> read) {
		return YaclOptions.decimal(name(section, key), describe(section, key, read.apply(ConfigData.EMPTY), read.apply(ClientSyncedConfig.get())),
				min, max, read.apply(ConfigData.EMPTY), () -> read.apply(ClientSyncedConfig.get()), v -> ConfigCommandSender.setGlobal(section, key, v));
	}

	/** Loot options share one name and description per setting, with the category filled in. */
	private static Option<Double> lootOption(LootCategory category, String setting, double min, double max, Function<ConfigData, Double> read) {
		String key = category.id() + "." + setting;
		Component categoryName = GuiText.t("loot_category." + category.id());
		Component name = YaclOptions.name(GuiText.t("option.loot." + setting, categoryName), "loot." + key);
		OptionDescription description = YaclOptions.describe(GuiText.t("option.loot." + setting + ".desc", categoryName),
				read.apply(ConfigData.EMPTY), read.apply(ClientSyncedConfig.get()), "loot." + key);
		return YaclOptions.decimal(name, description, min, max, read.apply(ConfigData.EMPTY), () -> read.apply(ClientSyncedConfig.get()),
				v -> ConfigCommandSender.setGlobal("loot", key, v));
	}

	private static Option<ExistingItemPolicy> existingItems() {
		ExistingItemPolicy current = ClientSyncedConfig.get().existingItems();
		return Option.<ExistingItemPolicy>createBuilder()
				.name(name("existing_items", "policy"))
				.description(describe("existing_items", "policy", ExistingItemPolicy.VANILLA, current))
				.binding(YaclOptions.binding(ExistingItemPolicy.VANILLA, () -> ClientSyncedConfig.get().existingItems(),
						v -> ConfigCommandSender.setGlobal("existing_items", "policy", v.id())))
				.controller(option -> EnumControllerBuilder.create(option).enumClass(ExistingItemPolicy.class)
						.formatValue(policy -> GuiText.t("existing_items." + policy.id())))
				.available(ConfigCommandSender.canEdit())
				.build();
	}
}
