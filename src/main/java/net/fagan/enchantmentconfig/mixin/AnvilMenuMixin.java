package net.fagan.enchantmentconfig.mixin;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.world.inventory.AnvilMenu;

import net.fagan.enchantmentconfig.apply.AnvilRules;

/**
 * Makes the anvil cost formula configurable.
 *
 * <p>Why a mixin: Fabric API has no anvil cost event (its only anvil hook is the
 * {@code ALLOW_ENCHANTING} redirect on {@code canEnchant}), and the price is a chain of locals inside
 * {@code createResult}. Overwriting the method would break that Fabric redirect, so each rule is a
 * separate narrow hook on one expression. This is common code: {@code createResult} also runs on the
 * client whenever the slots change, and must reach the same result there (see {@link AnvilRules}).
 *
 * <p>Combining past the vanilla max level needs no hook: the clamp reads {@code getMaxLevel()}, which
 * already returns the configured {@code max_level}, both on the server and on synced clients.
 */
@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin {
	/**
	 * The three literal 40s in {@code createResult} are the "Too Expensive!" cap: the price that blocks
	 * enchanting a stack of items, and the two {@code cost >= 40} checks.
	 */
	@Expression("40")
	@ModifyExpressionValue(method = "createResult", at = @At("MIXINEXTRAS:EXPRESSION"), require = 3)
	private int enchanmentconfig$tooExpensiveCap(int original) {
		return AnvilRules.tooExpensiveCap();
	}

	/** Vanilla lowers a rename-only price to 39 so renaming never becomes too expensive. */
	@Expression("39")
	@ModifyExpressionValue(method = "createResult", at = @At("MIXINEXTRAS:EXPRESSION"))
	private int enchanmentconfig$renameOnlyMaxCost(int original) {
		return AnvilRules.renameOnlyMaxCost();
	}

	/**
	 * Scales the prior-work penalty as it is summed from both inputs. {@code tax} is stored twice: its
	 * initial 0 (scaling it changes nothing) and the sum of the two {@code repair_cost} values.
	 */
	@ModifyVariable(method = "createResult", at = @At("STORE"), name = "tax")
	private long enchanmentconfig$priorWorkPenalty(long tax) {
		return AnvilRules.priorWorkPenalty(tax);
	}

	/** The fee for one applied enchantment, after vanilla's halving for books. */
	@Definition(id = "fee", local = @Local(type = int.class, name = "fee"))
	@Definition(id = "level", local = @Local(type = int.class, name = "level"))
	@Expression("fee * level")
	@ModifyExpressionValue(method = "createResult", at = @At("MIXINEXTRAS:EXPRESSION"))
	private int enchanmentconfig$enchantmentFee(int original, @Local(name = "usingBook") boolean usingBook) {
		return AnvilRules.enchantmentFee(original, usingBook);
	}

	/** {@code level = current == level ? level + 1 : max(level, current)}: the same-level upgrade test. */
	@Definition(id = "current", local = @Local(type = int.class, name = "current"))
	@Definition(id = "level", local = @Local(type = int.class, name = "level"))
	@Expression("current == level")
	@ModifyExpressionValue(method = "createResult", at = @At("MIXINEXTRAS:EXPRESSION"))
	private boolean enchanmentconfig$sameLevelUpgrade(boolean original) {
		return original && AnvilRules.sameLevelUpgrades();
	}
}
