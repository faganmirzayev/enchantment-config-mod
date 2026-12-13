package net.fagan.enchantmentconfig.mixin;

import java.util.List;
import java.util.stream.Stream;

import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.providers.EnchantmentProvider;

import net.fagan.enchantmentconfig.apply.EnchantingTableRules;
import net.fagan.enchantmentconfig.apply.MobEquipmentRules;
import net.fagan.enchantmentconfig.apply.PowerCap;

/**
 * Mob gear enchanting ({@code enchantItemFromProvider}, see {@link MobEquipmentRules}) and the
 * enchanting table's bookshelf multiplier and cap.
 *
 * <p>The bookshelf multiplier and cap: {@code getEnchantmentCost} is only called by the enchanting
 * table menu (checked against the 26.4 sources), so changing it cannot affect loot or mobs. Why a
 * mixin: Fabric API has no enchanting table event, and the count is a local inside a lambda of
 * {@code EnchantmentMenu.slotsChanged}; this method receives it as a plain argument.
 */
@Mixin(EnchantmentHelper.class)
abstract class EnchantmentHelperMixin {
	@ModifyVariable(method = "getEnchantmentCost", at = @At("HEAD"), argsOnly = true, name = "bookcases")
	private static int enchanmentconfig$bookshelfMultiplier(int bookcases) {
		return EnchantingTableRules.bookshelves(bookcases);
	}

	/** {@code if (bookcases > 15) bookcases = 15;}: both literals are the cap. */
	@Expression("15")
	@ModifyExpressionValue(method = "getEnchantmentCost", at = @At("MIXINEXTRAS:EXPRESSION"), require = 2)
	private static int enchanmentconfig$bookshelfCap(int original) {
		return EnchantingTableRules.bookshelfCap();
	}

	/** Very high power still finds enchantments, at their max level; see {@link PowerCap}. */
	@WrapOperation(method = "selectEnchantment", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getAvailableEnchantmentResults(ILnet/minecraft/world/item/ItemStack;Ljava/util/stream/Stream;)Ljava/util/List;"))
	private static List<EnchantmentInstance> enchanmentconfig$capPower(int power, ItemStack itemStack, Stream<Holder<Enchantment>> source,
			Operation<List<EnchantmentInstance>> original) {
		return PowerCap.available(power, itemStack, source, (p, item, candidates) -> original.call(p, item, candidates));
	}

	@WrapMethod(method = "enchantItemFromProvider")
	private static void enchanmentconfig$mobEquipment(ItemStack itemStack, HolderGetter.Provider registryAccess, ResourceKey<EnchantmentProvider> providerKey,
			DifficultyInstance difficulty, RandomSource random, Operation<Void> original) {
		MobEquipmentRules.enchantFromProvider(itemStack, registryAccess, providerKey, difficulty, random,
				() -> original.call(itemStack, registryAccess, providerKey, difficulty, random));
	}
}
