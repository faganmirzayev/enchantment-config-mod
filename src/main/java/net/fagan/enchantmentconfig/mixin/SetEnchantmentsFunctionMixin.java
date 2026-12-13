package net.fagan.enchantmentconfig.mixin;

import java.util.Map;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.SetEnchantmentsFunction;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProvider;

import net.fagan.enchantmentconfig.apply.LootRolls;
import net.fagan.enchantmentconfig.apply.SourceFilter;
import net.fagan.enchantmentconfig.apply.TradeRules;
import net.fagan.enchantmentconfig.config.AcquisitionSource;

/**
 * {@code set_enchantments} names its enchantments directly, so tags cannot filter it: trial chamber
 * vault books, trial spawner gear, and the trade_rebalance experiment's biome books and armor.
 * Disallowed enchantments are taken off again. A trade left with none of the enchantments it meant to
 * sell becomes empty, which makes vanilla skip that trade and roll another; loot keeps the plain item.
 */
@Mixin(SetEnchantmentsFunction.class)
abstract class SetEnchantmentsFunctionMixin {
	@Shadow
	@Final
	private Map<Holder<Enchantment>, Holder<ContextIntProvider>> enchantments;

	@ModifyReturnValue(method = "run", at = @At("RETURN"))
	private ItemStack enchanmentconfig$filter(ItemStack result, ItemStack itemStack, LootContext context) {
		AcquisitionSource source = LootRolls.sourceOf(context);
		if (source == null) {
			return result;
		}
		if (SourceFilter.isActive()) {
			boolean[] anyAllowed = {false};
			EnchantmentHelper.updateEnchantments(result, mutable -> {
				for (Holder<Enchantment> enchantment : enchantments.keySet()) {
					if (SourceFilter.allows(enchantment, source)) {
						anyAllowed[0] = true;
					} else {
						mutable.set(enchantment, 0);
					}
				}
			});
			if (!anyAllowed[0] && !enchantments.isEmpty() && source == AcquisitionSource.VILLAGER_TRADES) {
				return ItemStack.EMPTY;
			}
		}
		if (source == AcquisitionSource.VILLAGER_TRADES) {
			TradeRules.capLevels(result);
		}
		return result;
	}
}
