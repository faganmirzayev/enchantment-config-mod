package net.fagan.enchantmentconfig.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;

import net.fagan.enchantmentconfig.apply.GrindstoneRules;

/**
 * The grindstone result slot: scales the XP refund and, for "transfer to book", consumes one book and
 * leaves the disenchanted item behind instead of destroying both inputs.
 *
 * <p>Why a mixin: the slot is an anonymous class in {@code GrindstoneMenu} ({@code $4}, checked against
 * the 26.4 jar together with its synthetic {@code this$0}/{@code val$access} fields), and Fabric API has
 * no grindstone event.
 */
@Mixin(targets = "net.minecraft.world.inventory.GrindstoneMenu$4")
abstract class GrindstoneResultSlotMixin {
	@Shadow
	@Final
	GrindstoneMenu this$0;

	@Shadow
	@Final
	ContainerLevelAccess val$access;

	@ModifyReturnValue(method = "getExperienceAmount", at = @At("RETURN"))
	private int enchanmentconfig$scaleXp(int original) {
		return GrindstoneRules.xpRefund(original);
	}

	@Inject(method = "onTake", at = @At("HEAD"), cancellable = true)
	private void enchanmentconfig$takeTransfer(Player player, ItemStack carried, CallbackInfo ci) {
		GrindstoneMenuAccessor menu = (GrindstoneMenuAccessor) this.this$0;
		Container slots = menu.enchanmentconfig$getRepairSlots();
		GrindstoneRules.Transfer transfer = GrindstoneRules.findTransfer(slots.getItem(0), slots.getItem(1));
		if (transfer == null) {
			return;
		}

		// Same sound as vanilla grinding, but no XP: the enchantments were kept, not destroyed.
		this.val$access.execute((level, pos) -> level.levelEvent(1042, pos, 0));
		ItemStack item = slots.getItem(transfer.itemSlot());
		ItemStack books = slots.getItem(transfer.bookSlot());
		slots.setItem(transfer.itemSlot(), menu.enchanmentconfig$removeNonCursesFrom(item.copy()));
		slots.setItem(transfer.bookSlot(), books.getCount() > 1 ? books.copyWithCount(books.getCount() - 1) : ItemStack.EMPTY);
		ci.cancel();
	}
}
