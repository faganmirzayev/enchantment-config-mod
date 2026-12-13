package net.fagan.enchantmentconfig.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;

import net.fagan.enchantmentconfig.apply.ExistingItemRules;

/**
 * Villagers and wandering traders set their trading player right before the trade screen sends their
 * offers, so trades rolled before a config change are fixed by the {@code existing_items} policy then.
 */
@Mixin(AbstractVillager.class)
abstract class AbstractVillagerMixin {
	@Inject(method = "setTradingPlayer", at = @At("HEAD"))
	private void enchanmentconfig$fixOffers(@Nullable Player player, CallbackInfo ci) {
		AbstractVillager self = (AbstractVillager) (Object) this;
		if (player != null && !self.level().isClientSide()) {
			ExistingItemRules.fixOffers(self.getOffers());
		}
	}
}
