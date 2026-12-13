package net.fagan.enchantmentconfig.mixin;

import java.util.Optional;
import java.util.stream.Stream;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction;

import net.fagan.enchantmentconfig.apply.LootRolls;
import net.fagan.enchantmentconfig.apply.LootRules;
import net.fagan.enchantmentconfig.apply.SourceFilter;
import net.fagan.enchantmentconfig.apply.TradeRules;
import net.fagan.enchantmentconfig.config.AcquisitionSource;

/**
 * {@code enchant_with_levels}: enchants like the enchanting table at a given power. Used for chest
 * and fishing loot and for the enchanted tools and armor villagers sell.
 */
@Mixin(EnchantWithLevelsFunction.class)
abstract class EnchantWithLevelsFunctionMixin {
	@Inject(method = "run", at = @At("HEAD"), cancellable = true)
	private void enchanmentconfig$enchantChance(ItemStack itemStack, LootContext context, CallbackInfoReturnable<ItemStack> cir) {
		if (LootRules.skipEnchanting(context)) {
			cir.setReturnValue(itemStack);
		}
	}

	@WrapOperation(method = "run", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;enchantItem(Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/item/ItemStack;ILnet/minecraft/core/HolderLookup$Provider;Ljava/util/Optional;)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack enchanmentconfig$enchant(RandomSource random, ItemStack itemStack, int power, HolderLookup.Provider registries,
			Optional<? extends HolderSet<Enchantment>> options, Operation<ItemStack> original, ItemStack runStack, LootContext context) {
		AcquisitionSource source = LootRolls.sourceOf(context);
		int scaled = LootRules.scalePower(context, power);
		ItemStack result;
		if (source == null || !SourceFilter.isActive()) {
			result = original.call(random, itemStack, scaled, registries, options);
		} else {
			Stream<Holder<Enchantment>> candidates = options.isPresent()
					? options.get().stream()
					: registries.lookupOrThrow(Registries.ENCHANTMENT).listElements().map(holder -> (Holder<Enchantment>) holder);
			result = EnchantmentHelper.enchantItem(random, itemStack, scaled, SourceFilter.filter(candidates, source));
		}
		if (source == AcquisitionSource.VILLAGER_TRADES) {
			TradeRules.capLevels(result);
		}
		return result;
	}
}
