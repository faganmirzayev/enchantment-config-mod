package net.fagan.enchantmentconfig.apply;

import java.util.stream.Stream;

import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.config.AcquisitionSource;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.config.EnchantmentSources;

/**
 * The single answer to "may this random source hand out this enchantment?": no if the enchantment is
 * disabled, or if its {@code sources} switch for that source is off.
 *
 * <p>The phase 1 tag filter already keeps disabled enchantments out of the tags vanilla rolls from,
 * but loot tables, trades and enchantment providers can also name an enchantment directly (ancient
 * city swift_sneak, bastion soul_speed, raid crossbows...). Every hook that rolls enchantments for
 * a source asks this class, so both kinds of reference are covered. Only server-side code rolls, so
 * the server's own snapshot is read.
 */
public final class SourceFilter {
	private static volatile @Nullable ConfigData checked;
	private static volatile boolean anyRestriction;

	private SourceFilter() { }

	public static boolean allows(Holder<Enchantment> enchantment, AcquisitionSource source) {
		ConfigData config = ConfigManager.get();
		if (!hasRestrictions(config)) {
			return true;
		}
		EnchantmentSettings settings = enchantment.unwrapKey().map(key -> config.get(key.identifier())).orElse(null);
		return settings == null || (settings.enabled() && settings.sources().allows(source));
	}

	/** Whether any enchantment is disabled or has a source switched off; false means nothing to filter. */
	public static boolean isActive() {
		return hasRestrictions(ConfigManager.get());
	}

	public static Stream<Holder<Enchantment>> filter(Stream<Holder<Enchantment>> candidates, @Nullable AcquisitionSource source) {
		return source == null || !isActive() ? candidates : candidates.filter(holder -> allows(holder, source));
	}

	/**
	 * Undoes what a provider or function did to the enchantments the source may not give: each one goes
	 * back to the level it had in {@code before} (usually absent). Returns whether anything changed.
	 */
	public static boolean revertDisallowed(ItemStack stack, ItemEnchantments before, AcquisitionSource source) {
		ItemEnchantments after = EnchantmentHelper.getEnchantmentsForCrafting(stack);
		boolean[] changed = {false};
		EnchantmentHelper.updateEnchantments(stack, mutable -> {
			for (Holder<Enchantment> enchantment : after.keySet()) {
				int old = before.getLevel(enchantment);
				if (after.getLevel(enchantment) != old && !allows(enchantment, source)) {
					mutable.set(enchantment, old);
					changed[0] = true;
				}
			}
		});
		return changed[0];
	}

	private static boolean hasRestrictions(ConfigData config) {
		if (config != checked) {
			anyRestriction = config.enchantments().values().stream()
					.anyMatch(s -> !s.enabled() || !s.sources().equals(EnchantmentSources.ALL));
			checked = config;
		}
		return anyRestriction;
	}
}
