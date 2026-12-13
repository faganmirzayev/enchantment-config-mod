package net.fagan.enchantmentconfig.mixin;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ServerLevelAccessor;

import net.fagan.enchantmentconfig.apply.MobEquipmentRules;

/**
 * {@code enchantSpawnedEquipment} decides, per worn item, whether a spawning mob's gear is enchanted:
 * {@code random.nextFloat() < chance * difficulty.getSpecialMultiplier()}. The product is replaced.
 */
@Mixin(Mob.class)
abstract class MobMixin {
	@Definition(id = "getSpecialMultiplier", method = "Lnet/minecraft/world/DifficultyInstance;getSpecialMultiplier()F")
	@Expression("? * ?.getSpecialMultiplier()")
	@ModifyExpressionValue(method = "enchantSpawnedEquipment", at = @At("MIXINEXTRAS:EXPRESSION"))
	private float enchanmentconfig$chance(float vanilla, ServerLevelAccessor level, EquipmentSlot slot, RandomSource random, float chance, DifficultyInstance difficulty) {
		return MobEquipmentRules.chance(vanilla, slot, difficulty);
	}
}
