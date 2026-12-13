package net.fagan.enchantmentconfig.apply;

import net.minecraft.util.context.ContextKeySet;

import org.jspecify.annotations.Nullable;

/**
 * Added to {@code LootContext} by a mixin: the {@code type} of the outermost loot table being rolled
 * with the context, or null when the context is not rolling a table (a villager trade, a command).
 */
public interface LootRollType {
	@Nullable ContextKeySet enchanmentconfig$tableType();

	void enchanmentconfig$setTableType(@Nullable ContextKeySet type);
}
