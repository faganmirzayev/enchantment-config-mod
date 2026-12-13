package net.fagan.enchantmentconfig.mixin;

import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.world.item.enchantment.EnchantmentHelper;

import net.fagan.enchantmentconfig.apply.EnchantingTableRules;

/**
 * The bookshelf multiplier and cap. {@code getEnchantmentCost} is only called by the enchanting
 * table menu (checked against the 26.4 sources), so changing it cannot affect loot or mobs. Why a
 * mixin: Fabric API has no enchanting table event, and the count is a local inside a lambda of
 * {@code EnchantmentMenu.slotsChanged}; this method receives it as a plain argument.
 */
@Mixin(EnchantmentHelper.class)
abstract class EnchantmentHelperMixin {
	@ModifyVariable(method = "getEnchantmentCost", at = @At("HEAD"), argsOnly = true, name = "bookcases")
	private static int enchanmentconfig$bookshelfMultiplier(int bookcases) {
		return EnchantingTableRules.bookshelves(bookcases);
	}

	/** {@code if (bookcases > 15) bookcases = 15;}: both literals are the cap. */
	@Expression("15")
	@ModifyExpressionValue(method = "getEnchantmentCost", at = @At("MIXINEXTRAS:EXPRESSION"), require = 2)
	private static int enchanmentconfig$bookshelfCap(int original) {
		return EnchantingTableRules.bookshelfCap();
	}
}
