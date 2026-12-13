package net.fagan.enchantmentconfig.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.TradeCost;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.level.storage.loot.LootContext;

import net.fagan.enchantmentconfig.apply.TradeRules;

/**
 * {@code getOffer} turns a data-driven trade into an offer. Its only direct {@code toItemCost} call is
 * the main price ("wants"), computed after the item modifiers ran, so the finished result is known.
 * The optional second cost (the plain book for librarian trades) is computed in a lambda and is left alone.
 */
@Mixin(VillagerTrade.class)
abstract class VillagerTradeMixin {
	@WrapOperation(method = "getOffer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/trading/TradeCost;toItemCost(Lnet/minecraft/world/level/storage/loot/LootContext;I)Lnet/minecraft/world/item/trading/ItemCost;"))
	private ItemCost enchanmentconfig$bookPrice(TradeCost wants, LootContext context, int additionalCost, Operation<ItemCost> original,
			@Local ItemStack result) {
		return TradeRules.bookPrice(original.call(wants, context, additionalCost), result);
	}
}
