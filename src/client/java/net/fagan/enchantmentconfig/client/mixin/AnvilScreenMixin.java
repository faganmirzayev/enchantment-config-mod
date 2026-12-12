package net.fagan.enchantmentconfig.client.mixin;

import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.gui.screens.inventory.AnvilScreen;

import net.fagan.enchantmentconfig.apply.AnvilRules;

/**
 * The anvil screen decides on its own whether to print "Too Expensive!" ({@code cost >= 40}); the
 * menu only syncs the number. Without this hook a raised or disabled cap would still show the
 * message. Why a mixin: Fabric API has no event for this label. {@link AnvilRules} reads the config
 * the server synced, so the label follows the server's cap.
 */
@Mixin(AnvilScreen.class)
abstract class AnvilScreenMixin {
	@Expression("40")
	@ModifyExpressionValue(method = "extractLabels", at = @At("MIXINEXTRAS:EXPRESSION"))
	private int enchanmentconfig$tooExpensiveCap(int original) {
		return AnvilRules.tooExpensiveCap();
	}
}
