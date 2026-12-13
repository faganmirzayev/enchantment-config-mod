package net.fagan.enchantmentconfig.mixin;

import java.util.List;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;

import net.fagan.enchantmentconfig.apply.EnchantingTableRules;
import net.fagan.enchantmentconfig.network.EnchantPreview;

/**
 * Per-slot lapis and level costs, the enchantment count of table rolls, and the full-roll preview.
 *
 * <p>Why a mixin: Fabric API has no enchanting table event. Vanilla uses one local,
 * {@code enchantmentCost = buttonId + 1}, as both the lapis and the level cost, so each use is
 * hooked separately: the two checks in {@code clickMenuButton} (which also run on the client, with
 * the synced config) and the three uses in its server-side lambda ({@code lambda$clickMenuButton$0},
 * named as in the 26.4 jar: level charge, lapis consumption, and the advancement trigger's level count).
 */
@Mixin(EnchantmentMenu.class)
abstract class EnchantmentMenuMixin {
	@Shadow
	@Final
	private RandomSource random;

	@Shadow
	@Final
	public int[] costs;

	@Unique
	private @Nullable Player enchanmentconfig$player;

	@Shadow
	private List<EnchantmentInstance> getEnchantmentList(HolderGetter.Provider access, ItemStack itemStack, int slot, int enchantmentCost) {
		throw new AssertionError();
	}

	@Inject(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V", at = @At("TAIL"))
	private void enchanmentconfig$rememberPlayer(int containerId, Inventory inventory, ContainerLevelAccess access, CallbackInfo ci) {
		this.enchanmentconfig$player = inventory.player;
	}

	// --- costs: the checks before enchanting ---

	/** With a lapis cost of 0, an empty lapis slot must not block the button. */
	@Definition(id = "currency", local = @Local(type = ItemStack.class, name = "currency"))
	@Definition(id = "isEmpty", method = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z")
	@Expression("currency.isEmpty()")
	@ModifyExpressionValue(method = "clickMenuButton", at = @At("MIXINEXTRAS:EXPRESSION"))
	private boolean enchanmentconfig$lapisRequired(boolean empty, @Local(argsOnly = true) int buttonId) {
		return empty && EnchantingTableRules.lapisCost(buttonId) > 0;
	}

	@Definition(id = "currency", local = @Local(type = ItemStack.class, name = "currency"))
	@Definition(id = "getCount", method = "Lnet/minecraft/world/item/ItemStack;getCount()I")
	@Definition(id = "enchantmentCost", local = @Local(type = int.class, name = "enchantmentCost"))
	@Expression("currency.getCount() < enchantmentCost")
	@ModifyExpressionValue(method = "clickMenuButton", at = @At("MIXINEXTRAS:EXPRESSION"))
	private boolean enchanmentconfig$notEnoughLapis(boolean original, @Local(name = "currency") ItemStack currency, @Local(argsOnly = true) int buttonId) {
		return currency.getCount() < EnchantingTableRules.lapisCost(buttonId);
	}

	@Definition(id = "player", local = @Local(type = Player.class, argsOnly = true))
	@Definition(id = "experienceLevel", field = "Lnet/minecraft/world/entity/player/Player;experienceLevel:I")
	@Definition(id = "enchantmentCost", local = @Local(type = int.class, name = "enchantmentCost"))
	@Expression("player.experienceLevel < enchantmentCost")
	@ModifyExpressionValue(method = "clickMenuButton", at = @At("MIXINEXTRAS:EXPRESSION"))
	private boolean enchanmentconfig$notEnoughLevels(boolean original, @Local(argsOnly = true) Player player, @Local(argsOnly = true) int buttonId) {
		return player.experienceLevel < EnchantingTableRules.levelCost(buttonId);
	}

	// --- costs: what is charged (server only; the first int argument of the lambda is buttonId) ---

	@ModifyArg(method = "lambda$clickMenuButton$0", index = 1,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;onEnchantmentPerformed(Lnet/minecraft/world/item/ItemStack;I)V"))
	private int enchanmentconfig$chargeLevels(int levels, @Local(argsOnly = true, ordinal = 0) int buttonId) {
		return EnchantingTableRules.levelCost(buttonId);
	}

	@ModifyArg(method = "lambda$clickMenuButton$0", index = 0,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;consume(ILnet/minecraft/world/entity/LivingEntity;)V"))
	private int enchanmentconfig$consumeLapis(int lapis, @Local(argsOnly = true, ordinal = 0) int buttonId) {
		return EnchantingTableRules.lapisCost(buttonId);
	}

	/** The {@code enchanted_item} advancement trigger counts the levels spent. */
	@ModifyArg(method = "lambda$clickMenuButton$0", index = 2,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/triggers/EnchantedItemTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;I)V"))
	private int enchanmentconfig$triggerLevels(int levels, @Local(argsOnly = true, ordinal = 0) int buttonId) {
		return EnchantingTableRules.levelCost(buttonId);
	}

	// --- the roll ---

	/**
	 * {@code getEnchantmentList} is the table's own roll (loot and mobs call {@code selectEnchantment}
	 * directly), so the count limits only reach the table. It runs on the server only.
	 */
	@ModifyReturnValue(method = "getEnchantmentList", at = @At("RETURN"))
	private List<EnchantmentInstance> enchanmentconfig$enchantmentCount(List<EnchantmentInstance> rolled,
			HolderGetter.Provider access, ItemStack itemStack, int slot, int enchantmentCost) {
		return EnchantingTableRules.adjustCount(rolled, this.random, access, itemStack, enchantmentCost);
	}

	/** After the server has rolled the three slots, tells the player's client every enchantment they will give. */
	@Inject(method = "lambda$slotsChanged$0", at = @At("TAIL"))
	private void enchanmentconfig$sendPreview(ItemStack itemStack, Level level, BlockPos pos, CallbackInfo ci) {
		if (!EnchantingTableRules.showAllEnchantments() || !(this.enchanmentconfig$player instanceof ServerPlayer player)) {
			return;
		}
		EnchantmentMenu self = (EnchantmentMenu) (Object) this;
		EnchantPreview.send(player, self.containerId, slot -> this.costs[slot] > 0
				? this.getEnchantmentList(level.registryAccess(), itemStack, slot, this.costs[slot])
				: List.of());
	}
}
