package net.fagan.enchantmentconfig.mixin;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;

import net.fagan.enchantmentconfig.apply.LootRollType;

/**
 * Every way of rolling a loot table ends in this overload, and nested tables call it again with the
 * same context, so the outermost table's type is recorded for the duration of the roll.
 */
@Mixin(LootTable.class)
abstract class LootTableMixin {
	@WrapMethod(method = "getRandomItemsRaw(Lnet/minecraft/world/level/storage/loot/LootContext;Ljava/util/function/Consumer;)V")
	private void enchanmentconfig$recordTableType(LootContext context, Consumer<ItemStack> output, Operation<Void> original) {
		LootRollType roll = (LootRollType) context;
		if (roll.enchanmentconfig$tableType() != null) {
			original.call(context, output);
			return;
		}
		roll.enchanmentconfig$setTableType(((LootTable) (Object) this).getParamSet());
		try {
			original.call(context, output);
		} finally {
			roll.enchanmentconfig$setTableType(null);
		}
	}
}
