package net.fagan.enchantmentconfig.apply;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

/**
 * Keeps very high enchanting power useful. Each enchantment level only matches a window of power
 * (Sharpness V: 45..65), so a power far above every window, which big bookshelf or mob power
 * settings produce, used to match nothing and leave the item unenchanted. Above
 * {@link #VANILLA_REACH}, an enchantment whose whole range lies below the power is offered at its
 * max level instead, as if the power were the top of its range.
 *
 * <p>Vanilla never gets here: the table's 30 levels, loot's 39 and mob gear's 22, plus the item's
 * enchantability bonus and the 15% random spread, stay at or below 60. So unmodified settings keep
 * vanilla's exact results and random sequence.
 */
public final class PowerCap {
	/** The highest power vanilla's own rolls can reach (39 + 1 + 2 * 25 / 4, plus 15%). */
	public static final int VANILLA_REACH = 60;

	private PowerCap() { }

	/** Lookup that {@link EnchantmentHelper#getAvailableEnchantmentResults} performs, possibly wrapped by other mods. */
	@FunctionalInterface
	public interface Lookup {
		List<EnchantmentInstance> find(int power, ItemStack item, Stream<Holder<Enchantment>> candidates);
	}

	/** {@code getAvailableEnchantmentResults} with the cap applied to each candidate above {@link #VANILLA_REACH}. */
	public static List<EnchantmentInstance> available(int power, ItemStack item, Stream<Holder<Enchantment>> candidates, Lookup lookup) {
		if (power <= VANILLA_REACH) {
			return lookup.find(power, item, candidates);
		}
		List<EnchantmentInstance> results = new ArrayList<>();
		candidates.forEach(holder -> {
			Enchantment enchantment = holder.value();
			int top = enchantment.getMaxCost(enchantment.getMaxLevel());
			results.addAll(lookup.find(Math.min(power, top), item, Stream.of(holder)));
		});
		return results;
	}

	/** The same, with vanilla's lookup; for code that calls it directly. */
	public static List<EnchantmentInstance> available(int power, ItemStack item, Stream<Holder<Enchantment>> candidates) {
		return available(power, item, candidates, EnchantmentHelper::getAvailableEnchantmentResults);
	}
}
