package net.fagan.enchantmentconfig.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.Holder;
import net.minecraft.world.item.enchantment.Enchantment;

import net.fagan.enchantmentconfig.apply.ConflictRules;
import net.fagan.enchantmentconfig.config.EffectiveConfig;

/** {@code areCompatible} is the only place vanilla reads {@code exclusiveSet}, so it is the single hook for conflict rules. */
@Mixin(Enchantment.class)
abstract class EnchantmentMixin {
	@Inject(method = "areCompatible", at = @At("HEAD"), cancellable = true)
	private static void enchanmentconfig$applyConflictRules(Holder<Enchantment> a, Holder<Enchantment> b, CallbackInfoReturnable<Boolean> cir) {
		Boolean forced = ConflictRules.areCompatible(EffectiveConfig.get(), a, b);
		if (forced != null) {
			cir.setReturnValue(forced);
		}
	}
}
