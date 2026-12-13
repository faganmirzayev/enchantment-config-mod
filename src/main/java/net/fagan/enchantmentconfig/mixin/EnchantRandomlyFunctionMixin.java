package net.fagan.enchantmentconfig.mixin;

import java.util.List;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction;

import net.fagan.enchantmentconfig.apply.LootRolls;
import net.fagan.enchantmentconfig.apply.LootRules;
import net.fagan.enchantmentconfig.apply.SourceFilter;
import net.fagan.enchantmentconfig.apply.TradeRules;
import net.fagan.enchantmentconfig.config.AcquisitionSource;

/**
 * {@code enchant_randomly}: librarian books (over {@code #tradeable}) and most enchanted loot. It
 * picks one candidate uniformly, then a level uniformly between the enchantment's min and max, and
 * for trades derives the price from that level, so the level cap is applied before the price exists.
 */
@Mixin(EnchantRandomlyFunction.class)
abstract class EnchantRandomlyFunctionMixin {
	@Inject(method = "run", at = @At("HEAD"), cancellable = true)
	private void enchanmentconfig$enchantChance(ItemStack itemStack, LootContext context, CallbackInfoReturnable<ItemStack> cir) {
		if (LootRules.skipEnchanting(context)) {
			cir.setReturnValue(itemStack);
		}
	}

	@Definition(id = "toList", method = "Ljava/util/stream/Stream;toList()Ljava/util/List;")
	@Expression("?.toList()")
	@ModifyExpressionValue(method = "run", at = @At("MIXINEXTRAS:EXPRESSION"))
	private List<Holder<Enchantment>> enchanmentconfig$filterCandidates(List<Holder<Enchantment>> candidates, ItemStack itemStack, LootContext context) {
		AcquisitionSource source = LootRolls.sourceOf(context);
		return source == null || !SourceFilter.isActive() ? candidates : SourceFilter.filter(candidates.stream(), source).toList();
	}

	@Definition(id = "nextInt", method = "Lnet/minecraft/util/Mth;nextInt(Lnet/minecraft/util/RandomSource;II)I")
	@Expression("nextInt(?, ?, ?)")
	@WrapOperation(method = "enchantItem", at = @At("MIXINEXTRAS:EXPRESSION"))
	private int enchanmentconfig$level(RandomSource random, int min, int max, Operation<Integer> original,
			ItemStack itemStack, Holder<Enchantment> enchantment, LootContext context) {
		if (LootRolls.sourceOf(context) == AcquisitionSource.VILLAGER_TRADES) {
			return original.call(random, min, Math.max(min, Math.min(max, TradeRules.maxLevel(enchantment))));
		}
		return LootRules.scaleLevel(context, enchantment, original.call(random, min, max));
	}
}
