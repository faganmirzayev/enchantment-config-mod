package net.fagan.enchantmentconfig.apply;

import net.fabricmc.fabric.api.item.v1.EnchantingContext;
import net.fabricmc.fabric.api.item.v1.EnchantmentEvents;
import net.fabricmc.fabric.api.util.TriState;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.config.EffectiveConfig;

/**
 * Applies {@code supported_items} add/remove when the game asks whether an item can take an enchantment.
 *
 * <p>Why not rewrite {@code supported_items} during registry loading: it is usually an item tag, and
 * item tag contents are not readable while enchantments load (verified: the tag is still unbound),
 * so items cannot be removed from it there. Fabric's {@link EnchantmentEvents#ALLOW_ENCHANTING}
 * covers the anvil, {@code /enchant}, {@code enchant_randomly}, the enchanting table,
 * {@code enchant_with_levels} and mob equipment, and being a query-time check it applies immediately.
 *
 * <p>Removed items are refused everywhere. Added items follow vanilla's supported/primary split:
 * they are accepted for the anvil, {@code /enchant} and random loot, and also offered by the
 * enchanting table only when the enchantment has no separate {@code primary_items} list.
 */
public final class SupportedItemRules {
	private SupportedItemRules() { }

	public static void register() {
		EnchantmentEvents.ALLOW_ENCHANTING.register(SupportedItemRules::allow);
	}

	private static TriState allow(Holder<Enchantment> enchantment, ItemStack target, EnchantingContext context) {
		Identifier enchantmentId = enchantment.unwrapKey().map(k -> k.identifier()).orElse(null);
		EnchantmentSettings settings = enchantmentId == null ? null : EffectiveConfig.get().get(enchantmentId);
		if (settings == null || settings.supportedItemsAdd().isEmpty() && settings.supportedItemsRemove().isEmpty()) {
			return TriState.DEFAULT;
		}

		Identifier itemId = target.typeHolder().unwrapKey().map(k -> k.identifier()).orElse(null);
		if (itemId == null) {
			return TriState.DEFAULT;
		}

		if (settings.supportedItemsRemove().contains(itemId)) {
			return TriState.FALSE;
		}

		if (settings.supportedItemsAdd().contains(itemId)
				&& (context == EnchantingContext.ACCEPTABLE || enchantment.value().definition().primaryItems().isEmpty())) {
			return TriState.TRUE;
		}

		return TriState.DEFAULT;
	}
}
