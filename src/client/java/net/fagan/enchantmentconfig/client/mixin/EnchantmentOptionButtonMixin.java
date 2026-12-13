package net.fagan.enchantmentconfig.client.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.client.gui.components.inventory.EnchantmentOptionButton;

import net.fagan.enchantmentconfig.apply.EnchantingTableRules;

/**
 * The number on an enchanting button is the level a player needs. When a slot charges more levels
 * than its requirement, the player needs that many, so the button shows the higher number. Why a
 * mixin: the button draws {@code menu.costs[index]} directly and Fabric API has no event for it.
 */
@Mixin(EnchantmentOptionButton.class)
abstract class EnchantmentOptionButtonMixin {
	@Shadow
	@Final
	private int index;

	@ModifyVariable(method = "extractContents", at = @At("STORE"), name = "cost")
	private int enchanmentconfig$shownCost(int cost) {
		return EnchantingTableRules.requiredLevel(this.index, cost);
	}
}
