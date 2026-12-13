package net.fagan.enchantmentconfig.apply;

import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.config.AcquisitionSource;
import net.fagan.enchantmentconfig.config.LootCategory;

/**
 * Tells what a {@link LootContext} is rolling for, so the enchanting functions it runs know which
 * settings apply. Vanilla loot functions do not know which table called them, so a mixin on
 * {@code LootTable.getRandomItemsRaw} records the outermost table's type on the context; villager
 * trades are recognized by the parameter that only trade contexts carry.
 */
public final class LootRolls {
	private LootRolls() { }

	/** The random source the context rolls for, or null if it is none of them (e.g. {@code /item modify}). */
	public static @Nullable AcquisitionSource sourceOf(LootContext context) {
		if (context.hasParameter(LootContextParams.ADDITIONAL_COST_COMPONENT_ALLOWED)) {
			return AcquisitionSource.VILLAGER_TRADES;
		}
		ContextKeySet type = tableType(context);
		if (type == null) {
			return null;
		}
		return type == LootContextParamSets.EQUIPMENT ? AcquisitionSource.MOB_EQUIPMENT : AcquisitionSource.LOOT;
	}

	/** The loot settings group, or null when the context is not rolling a loot table (trades, mob gear tables). */
	public static @Nullable LootCategory categoryOf(LootContext context) {
		if (sourceOf(context) != AcquisitionSource.LOOT) {
			return null;
		}
		ContextKeySet type = tableType(context);
		if (type == LootContextParamSets.CHEST) {
			return LootCategory.CHESTS;
		} else if (type == LootContextParamSets.FISHING) {
			return LootCategory.FISHING;
		} else if (type == LootContextParamSets.ENTITY) {
			return LootCategory.MOB_DROPS;
		}
		return LootCategory.OTHER;
	}

	private static @Nullable ContextKeySet tableType(LootContext context) {
		return ((LootRollType) context).enchanmentconfig$tableType();
	}
}
