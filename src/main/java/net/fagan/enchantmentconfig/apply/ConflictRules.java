package net.fagan.enchantmentconfig.apply;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.Enchantment;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;

/**
 * Decides enchantment compatibility from the config, ahead of the vanilla exclusive sets.
 *
 * <p>Applied at query time rather than by rewriting {@code exclusive_set} during registry loading,
 * because exclusive sets are usually enchantment tags, which are not resolved yet at that point.
 * Being a query-time check, changes take effect immediately. Rules are symmetric: a conflict listed
 * on either enchantment applies to both, and "add" wins over "remove".
 */
public final class ConflictRules {
	private ConflictRules() { }

	/** Returns the forced result, or {@code null} to fall through to vanilla's exclusive sets. */
	public static @Nullable Boolean areCompatible(ConfigData config, Holder<Enchantment> a, Holder<Enchantment> b) {
		if (a.equals(b)) {
			return null;
		}

		if (config.noConflicts()) {
			return true;
		}

		Identifier idA = a.unwrapKey().map(k -> k.identifier()).orElse(null);
		Identifier idB = b.unwrapKey().map(k -> k.identifier()).orElse(null);
		if (idA == null || idB == null) {
			return null;
		}

		EnchantmentSettings sa = config.get(idA);
		EnchantmentSettings sb = config.get(idB);
		if (lists(sa, idB, true) || lists(sb, idA, true)) {
			return false;
		}

		if (lists(sa, idB, false) || lists(sb, idA, false)) {
			return true;
		}

		return null;
	}

	private static boolean lists(@Nullable EnchantmentSettings settings, Identifier other, boolean add) {
		return settings != null && (add ? settings.conflictsAdd() : settings.conflictsRemove()).contains(other);
	}
}
