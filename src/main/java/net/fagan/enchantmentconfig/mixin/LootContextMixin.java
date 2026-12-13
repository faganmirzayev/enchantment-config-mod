package net.fagan.enchantmentconfig.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.level.storage.loot.LootContext;

import net.fagan.enchantmentconfig.apply.LootRollType;

/** Stores which kind of loot table a context is rolling; see {@link net.fagan.enchantmentconfig.apply.LootRolls}. */
@Mixin(LootContext.class)
abstract class LootContextMixin implements LootRollType {
	@Unique
	private @Nullable ContextKeySet enchanmentconfig$tableType;

	@Override
	public @Nullable ContextKeySet enchanmentconfig$tableType() {
		return enchanmentconfig$tableType;
	}

	@Override
	public void enchanmentconfig$setTableType(@Nullable ContextKeySet type) {
		enchanmentconfig$tableType = type;
	}
}
