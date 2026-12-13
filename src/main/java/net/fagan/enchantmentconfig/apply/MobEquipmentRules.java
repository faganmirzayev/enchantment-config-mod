package net.fagan.enchantmentconfig.apply;

import java.util.Optional;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.providers.EnchantmentProvider;
import net.minecraft.world.item.enchantment.providers.EnchantmentsByCostWithDifficulty;
import net.minecraft.world.item.enchantment.providers.VanillaEnchantmentProviders;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.config.AcquisitionSource;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.MobEquipmentSettings;

/**
 * The {@code mob_equipment} section and the mob-equipment source filter.
 *
 * <p>Mobs get enchanted gear through enchantment providers ({@code mob_spawn_equipment} for normal
 * spawns and skeleton horsemen, single-enchantment providers for raids and pillagers). All of them
 * go through {@code EnchantmentHelper.enchantItemFromProvider}, which is hooked here; only the
 * enderman's {@code enderman_loot_drop} is left alone, because that "item" is an invisible tool used
 * to decide what block the enderman drops, not gear anyone can obtain. Mob gear from
 * {@code equipment} loot tables (trial spawners) is filtered by the loot function hooks instead.
 */
public final class MobEquipmentRules {
	private MobEquipmentRules() { }

	/**
	 * The chance that a spawning mob's item in {@code slot} is enchanted, replacing vanilla's
	 * {@code chance * difficulty factor} (passed in as {@code vanilla}).
	 */
	public static float chance(float vanilla, EquipmentSlot slot, DifficultyInstance difficulty) {
		MobEquipmentSettings settings = ConfigManager.get().mobEquipment();
		if (settings.weaponChance() == MobEquipmentSettings.VANILLA.weaponChance()
				&& settings.armorChance() == MobEquipmentSettings.VANILLA.armorChance()
				&& settings.scaleWithDifficulty()) {
			return vanilla;
		}
		double base = slot == EquipmentSlot.MAINHAND ? settings.weaponChance() : settings.armorChance();
		return (float) (settings.scaleWithDifficulty() ? base * difficulty.getSpecialMultiplier() : base);
	}

	/** Runs an enchantment provider for mob gear with the configured power and source filter. */
	public static void enchantFromProvider(ItemStack stack, HolderGetter.Provider access, ResourceKey<EnchantmentProvider> key,
			DifficultyInstance difficulty, RandomSource random, Runnable original) {
		if (key.equals(VanillaEnchantmentProviders.ENDERMAN_LOOT_DROP)) {
			original.run();
			return;
		}

		MobEquipmentSettings settings = ConfigManager.get().mobEquipment();
		Optional<? extends Holder<EnchantmentProvider>> provider = access.lookupOrThrow(Registries.ENCHANTMENT_PROVIDER).get(key);
		boolean spawnEquipment = key.equals(VanillaEnchantmentProviders.MOB_SPAWN_EQUIPMENT);
		if (provider.isPresent() && provider.get().value() instanceof EnchantmentsByCostWithDifficulty byCost
				&& ((spawnEquipment && !settings.vanillaPower()) || SourceFilter.isActive())) {
			enchantByCost(stack, byCost, spawnEquipment ? settings : null, difficulty, random);
			return;
		}

		if (!SourceFilter.isActive()) {
			original.run();
			return;
		}
		// Single-enchantment and other providers: let them run, then take back what is not allowed.
		ItemEnchantments before = EnchantmentHelper.getEnchantmentsForCrafting(stack);
		original.run();
		SourceFilter.revertDisallowed(stack, before, AcquisitionSource.MOB_EQUIPMENT);
	}

	/**
	 * Same steps as {@link EnchantmentsByCostWithDifficulty#enchant}, in the same order of random
	 * calls, but with filtered candidates and, for {@code mob_spawn_equipment}, the configured power.
	 */
	private static void enchantByCost(ItemStack stack, EnchantmentsByCostWithDifficulty provider, @Nullable MobEquipmentSettings settings,
			DifficultyInstance difficulty, RandomSource random) {
		int min = provider.minCost();
		int span = provider.maxCostSpan();
		float factor = difficulty.getSpecialMultiplier();
		if (settings != null) {
			min = settings.minPower();
			span = settings.maxPower() - settings.minPower();
			factor = settings.scaleWithDifficulty() ? factor : 1.0F;
		}
		int cost = Mth.randomBetweenInclusive(random, min, min + (int) (factor * span));
		EnchantmentHelper.updateEnchantments(stack, enchantments -> {
			for (EnchantmentInstance instance : EnchantmentHelper.selectEnchantment(random, stack, cost,
					SourceFilter.filter(provider.enchantments().stream(), AcquisitionSource.MOB_EQUIPMENT))) {
				enchantments.upgrade(instance.enchantment(), instance.level());
			}
		});
	}
}
