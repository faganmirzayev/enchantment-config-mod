package net.fagan.enchantmentconfig.command;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.IntegerArgument;

import net.fagan.enchantmentconfig.config.LootCategory;
import net.fagan.enchantmentconfig.config.LootSettings;
import net.fagan.enchantmentconfig.config.MobEquipmentSettings;
import net.fagan.enchantmentconfig.config.TradeSettings;

/**
 * The {@code villager_trades}, {@code loot} and {@code mob_equipment} options of
 * {@code /enchconfig get|set}. Loot keys are {@code <category>.<setting>}, as in the file, for example
 * {@code /enchconfig set loot chests.level_multiplier 1.5}.
 */
final class AcquisitionOptions {
	static final String VILLAGER_TRADES = "villager_trades";
	static final String LOOT = "loot";
	static final String MOB_EQUIPMENT = "mob_equipment";
	private static final String VALUE = GlobalSettingsCommand.VALUE;

	private AcquisitionOptions() { }

	static List<GlobalSettingsCommand.Option> options() {
		List<GlobalSettingsCommand.Option> options = new ArrayList<>();
		options.add(trades("book_price_multiplier", GlobalSettingsCommand.multiplier(), TradeSettings::bookPriceMultiplier,
				(t, c) -> t.withBookPriceMultiplier(DoubleArgument.getDouble(c, VALUE))));
		options.add(trades("book_min_price", IntegerArgument.integer(TradeSettings.MIN_PRICE, TradeSettings.MAX_PRICE), TradeSettings::bookMinPrice,
				(t, c) -> t.withBookMinPrice(IntegerArgument.getInteger(c, VALUE))));
		options.add(trades("book_max_price", IntegerArgument.integer(TradeSettings.MIN_PRICE, TradeSettings.MAX_PRICE), TradeSettings::bookMaxPrice,
				(t, c) -> t.withBookMaxPrice(IntegerArgument.getInteger(c, VALUE))));

		for (LootCategory category : LootCategory.values()) {
			options.add(loot(category, "enchant_chance", chance(), LootSettings.Category::enchantChance,
					(l, c) -> l.withEnchantChance(DoubleArgument.getDouble(c, VALUE))));
			options.add(loot(category, "level_multiplier", GlobalSettingsCommand.multiplier(), LootSettings.Category::levelMultiplier,
					(l, c) -> l.withLevelMultiplier(DoubleArgument.getDouble(c, VALUE))));
		}

		options.add(mobs("weapon_chance", chance(), MobEquipmentSettings::weaponChance,
				(m, c) -> m.withWeaponChance(DoubleArgument.getDouble(c, VALUE))));
		options.add(mobs("armor_chance", chance(), MobEquipmentSettings::armorChance,
				(m, c) -> m.withArmorChance(DoubleArgument.getDouble(c, VALUE))));
		options.add(mobs("scale_with_difficulty", BooleanArgument.bool(), MobEquipmentSettings::scaleWithDifficulty,
				(m, c) -> m.withScaleWithDifficulty(BooleanArgument.getBool(c, VALUE))));
		options.add(mobs("min_power", power(), MobEquipmentSettings::minPower,
				(m, c) -> m.withMinPower(IntegerArgument.getInteger(c, VALUE))));
		options.add(mobs("max_power", power(), MobEquipmentSettings::maxPower,
				(m, c) -> m.withMaxPower(IntegerArgument.getInteger(c, VALUE))));
		return options;
	}

	private static ArgumentType<Double> chance() {
		return DoubleArgument.doubleArg(0.0, 1.0);
	}

	private static ArgumentType<Integer> power() {
		return IntegerArgument.integer(MobEquipmentSettings.MIN_POWER, MobEquipmentSettings.MAX_POWER);
	}

	private static GlobalSettingsCommand.Option trades(String key, ArgumentType<?> argument, Function<TradeSettings, Object> read,
			BiFunction<TradeSettings, CommandContext<CommandSourceStack>, TradeSettings> write) {
		return new GlobalSettingsCommand.Option(VILLAGER_TRADES, key, argument, null, c -> read.apply(c.villagerTrades()),
				(c, ctx) -> c.withVillagerTrades(write.apply(c.villagerTrades(), ctx)));
	}

	private static GlobalSettingsCommand.Option loot(LootCategory category, String key, ArgumentType<?> argument,
			Function<LootSettings.Category, Object> read, BiFunction<LootSettings.Category, CommandContext<CommandSourceStack>, LootSettings.Category> write) {
		return new GlobalSettingsCommand.Option(LOOT, category.id() + "." + key, argument, null, c -> read.apply(c.loot().get(category)),
				(c, ctx) -> c.withLoot(c.loot().with(category, write.apply(c.loot().get(category), ctx))));
	}

	private static GlobalSettingsCommand.Option mobs(String key, ArgumentType<?> argument, Function<MobEquipmentSettings, Object> read,
			BiFunction<MobEquipmentSettings, CommandContext<CommandSourceStack>, MobEquipmentSettings> write) {
		return new GlobalSettingsCommand.Option(MOB_EQUIPMENT, key, argument, null, c -> read.apply(c.mobEquipment()),
				(c, ctx) -> c.withMobEquipment(write.apply(c.mobEquipment(), ctx)));
	}
}
