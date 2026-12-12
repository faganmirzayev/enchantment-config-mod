package net.fagan.enchantmentconfig.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;

/** Lets the result-slot mixin read the input slots and reuse vanilla's disenchanting for "transfer to book". */
@Mixin(GrindstoneMenu.class)
public interface GrindstoneMenuAccessor {
	@Accessor("repairSlots")
	Container enchanmentconfig$getRepairSlots();

	@Invoker("removeNonCursesFrom")
	ItemStack enchanmentconfig$removeNonCursesFrom(ItemStack item);
}
