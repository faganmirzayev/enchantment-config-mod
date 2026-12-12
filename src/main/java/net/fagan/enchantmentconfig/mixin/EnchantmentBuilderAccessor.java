package net.fagan.enchantmentconfig.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.core.HolderSet;
import net.minecraft.world.item.enchantment.Enchantment;

/** Lets {@code DefinitionModifier} replace the definition that Fabric's enchantment builder was created with. */
@Mixin(Enchantment.Builder.class)
public interface EnchantmentBuilderAccessor {
	@Accessor("definition")
	Enchantment.EnchantmentDefinition enchanmentconfig$getDefinition();

	@Mutable
	@Accessor("definition")
	void enchanmentconfig$setDefinition(Enchantment.EnchantmentDefinition definition);

	@Accessor("exclusiveSet")
	HolderSet<Enchantment> enchanmentconfig$getExclusiveSet();
}
