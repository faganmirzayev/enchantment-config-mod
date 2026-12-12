package net.fagan.enchantmentconfig.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;

import net.fagan.enchantmentconfig.apply.GrindstoneRules;

/**
 * Shows the enchanted book as the result of a "transfer to book". Why a mixin: Fabric API has no
 * grindstone event. This runs before vanilla's checks, which reject an item plus a book (different
 * items) and stacks of books.
 */
@Mixin(GrindstoneMenu.class)
abstract class GrindstoneMenuMixin {
	@Inject(method = "computeResult", at = @At("HEAD"), cancellable = true)
	private void enchanmentconfig$transferToBook(ItemStack input, ItemStack additional, CallbackInfoReturnable<ItemStack> cir) {
		GrindstoneRules.Transfer transfer = GrindstoneRules.findTransfer(input, additional);
		if (transfer != null) {
			cir.setReturnValue(transfer.book());
		}
	}
}
