package net.fagan.enchantmentconfig.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.item.ItemStack;

import net.fagan.enchantmentconfig.apply.GrindstoneRules;

/**
 * Lets the two grindstone input slots accept a plain book when "transfer to book" is on; vanilla
 * only accepts damageable or enchanted items. Why a mixin: the slots are anonymous classes in
 * {@code GrindstoneMenu} ({@code $2} and {@code $3}, checked against the 26.4 jar), and no event covers them.
 */
@Mixin(targets = {"net.minecraft.world.inventory.GrindstoneMenu$2", "net.minecraft.world.inventory.GrindstoneMenu$3"})
abstract class GrindstoneInputSlotMixin {
	@ModifyReturnValue(method = "mayPlace", at = @At("RETURN"))
	private boolean enchanmentconfig$acceptBook(boolean original, ItemStack stack) {
		return original || GrindstoneRules.acceptsBook(stack);
	}
}
