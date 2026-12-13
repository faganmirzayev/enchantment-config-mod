package net.fagan.enchantmentconfig.client.mixin;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.inventory.EnchantmentOptionButton;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.enchantment.Enchantment;

import net.fagan.enchantmentconfig.apply.EnchantingTableRules;
import net.fagan.enchantmentconfig.client.ClientEnchantPreview;
import net.fagan.enchantmentconfig.network.EnchantPreviewPayload;

/**
 * The enchanting screen works out on its own whether a button is usable and what its tooltip says,
 * from vanilla's fixed costs ({@code slot + 1} lapis and levels). These hooks make both follow the
 * costs the server synced, and add the full roll to the tooltip when {@code show_all_enchantments}
 * is on. Why a mixin: Fabric API has no event for this screen.
 */
@Mixin(EnchantmentScreen.class)
abstract class EnchantmentScreenMixin extends AbstractContainerScreen<EnchantmentMenu> {
	@Shadow
	@Final
	private EnchantmentOptionButton[] enchantmentOptions;

	private EnchantmentScreenMixin(EnchantmentMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	/** Recomputes which buttons are usable, with the configured lapis and level costs. */
	@Inject(method = "tickTooltipAndActiveState", at = @At("TAIL"))
	private void enchanmentconfig$activeState(CallbackInfo ci) {
		for (int i = 0; i < this.enchantmentOptions.length; i++) {
			int cost = this.menu.costs[i];
			this.enchantmentOptions[i].active = cost > 0
					&& (this.menu.getGoldCount() >= EnchantingTableRules.lapisCost(i)
							&& this.minecraft.player.experienceLevel >= EnchantingTableRules.requiredLevel(i, cost)
							|| this.minecraft.player.hasInfiniteMaterials());
		}
	}

	/** Vanilla's tooltip, with the configured costs and, if enabled, every enchantment of the roll. */
	@Inject(method = "getTooltip", at = @At("HEAD"), cancellable = true)
	private void enchanmentconfig$tooltip(int index, Component clue, CallbackInfoReturnable<Tooltip> cir) {
		List<Component> lines = new ArrayList<>();
		lines.add(clue);
		lines.addAll(this.enchanmentconfig$previewLines(index));

		if (this.minecraft.player.hasInfiniteMaterials()) {
			cir.setReturnValue(Tooltip.create(CommonComponents.joinLines(lines), null));
			return;
		}

		int lapisCost = EnchantingTableRules.lapisCost(index);
		int levelCost = EnchantingTableRules.levelCost(index);
		int required = EnchantingTableRules.requiredLevel(index, this.menu.costs[index]);
		List<Component> costs = new ArrayList<>();
		if (this.minecraft.player.experienceLevel < required) {
			costs.add(Component.translatable("container.enchant.level.requirement", required).withStyle(ChatFormatting.RED));
		} else {
			if (lapisCost > 0) {
				MutableComponent lapis = lapisCost == 1
						? Component.translatable("container.enchant.lapis.one")
						: Component.translatable("container.enchant.lapis.many", lapisCost);
				costs.add(lapis.withStyle(this.menu.getGoldCount() >= lapisCost ? ChatFormatting.GRAY : ChatFormatting.RED));
			}
			if (levelCost > 0) {
				MutableComponent levels = levelCost == 1
						? Component.translatable("container.enchant.level.one")
						: Component.translatable("container.enchant.level.many", levelCost);
				costs.add(levels.withStyle(ChatFormatting.GRAY));
			}
		}

		Component costText = CommonComponents.joinLines(costs);
		if (!costs.isEmpty()) {
			lines.add(CommonComponents.EMPTY);
			lines.add(costText);
		}
		cir.setReturnValue(Tooltip.create(CommonComponents.joinLines(lines), costText));
	}

	/** One line per enchantment of the slot's roll, if the server sent a preview for this menu. */
	@Unique
	private List<Component> enchanmentconfig$previewLines(int index) {
		List<EnchantPreviewPayload.Entry> preview = EnchantingTableRules.showAllEnchantments()
				? ClientEnchantPreview.forSlot(this.menu.containerId, index)
				: null;
		if (preview == null || preview.isEmpty() || this.minecraft.level == null) {
			return List.of();
		}

		List<Component> lines = new ArrayList<>();
		var registry = this.minecraft.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		for (EnchantPreviewPayload.Entry entry : preview) {
			registry.get(ResourceKey.create(Registries.ENCHANTMENT, entry.enchantment()))
					.ifPresent(holder -> lines.add(Component.literal(" ").append(Enchantment.getFullname(holder, entry.level()))));
		}
		return lines;
	}
}
