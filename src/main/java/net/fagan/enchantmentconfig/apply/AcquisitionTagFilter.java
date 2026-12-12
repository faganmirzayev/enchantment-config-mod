package net.fagan.enchantmentconfig.apply;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;

import net.fagan.enchantmentconfig.config.ConfigManager;

/**
 * Implements {@code enabled: false} by removing the enchantment from the tags that decide how it
 * can be obtained: the enchanting table, random loot, librarian trades and enchanted equipment.
 *
 * <p>The enchantment itself stays registered, so existing enchanted items keep working. The filter
 * runs whenever enchantment tags are built: at world load and on every data-pack reload. Clients
 * receive the filtered tags through the normal tag sync.
 */
public final class AcquisitionTagFilter {
	private static final Set<Identifier> ACQUISITION_TAGS = Set.of(
			EnchantmentTags.IN_ENCHANTING_TABLE.location(),
			EnchantmentTags.ON_RANDOM_LOOT.location(),
			EnchantmentTags.TRADEABLE.location(),
			EnchantmentTags.ON_MOB_SPAWN_EQUIPMENT.location(),
			EnchantmentTags.ON_TRADED_EQUIPMENT.location(),
			EnchantmentTags.TRADES_DESERT_COMMON.location(),
			EnchantmentTags.TRADES_JUNGLE_COMMON.location(),
			EnchantmentTags.TRADES_PLAINS_COMMON.location(),
			EnchantmentTags.TRADES_SAVANNA_COMMON.location(),
			EnchantmentTags.TRADES_SNOW_COMMON.location(),
			EnchantmentTags.TRADES_SWAMP_COMMON.location(),
			EnchantmentTags.TRADES_TAIGA_COMMON.location());

	private static volatile int lastRemoved;

	private AcquisitionTagFilter() { }

	/** Number of tag memberships removed the last time enchantment tags were built. */
	public static int lastRemovedCount() {
		return lastRemoved;
	}

	public static <T> Map<TagKey<T>, List<Holder<T>>> filter(ResourceKey<? extends Registry<T>> registryKey, Map<TagKey<T>, List<Holder<T>>> tags) {
		if (!registryKey.equals(Registries.ENCHANTMENT)) {
			return tags;
		}

		Set<Identifier> disabled = ConfigManager.get().disabledIds();
		Map<TagKey<T>, List<Holder<T>>> result = new HashMap<>(tags);
		int removed = 0;
		for (Map.Entry<TagKey<T>, List<Holder<T>>> entry : result.entrySet()) {
			if (disabled.isEmpty() || !ACQUISITION_TAGS.contains(entry.getKey().location())) {
				continue;
			}

			List<Holder<T>> kept = entry.getValue().stream().filter(holder -> !isDisabled(holder, disabled)).toList();
			removed += entry.getValue().size() - kept.size();
			entry.setValue(kept);
		}

		lastRemoved = removed;
		return Map.copyOf(result);
	}

	private static boolean isDisabled(Holder<?> holder, Set<Identifier> disabled) {
		return holder.unwrapKey().map(key -> disabled.contains(key.identifier())).orElse(false);
	}
}
