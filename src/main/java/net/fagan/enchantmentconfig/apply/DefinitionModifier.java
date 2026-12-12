package net.fagan.enchantmentconfig.apply;

import java.util.concurrent.atomic.AtomicInteger;

import net.fabricmc.fabric.api.event.registry.DynamicRegistrySetupCallback;
import net.fabricmc.fabric.api.item.v1.EnchantmentEvents;
import net.fabricmc.fabric.api.item.v1.ResourceSource;

import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.enchantment.Enchantment;

import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.mixin.EnchantmentBuilderAccessor;

/**
 * Applies max level and weight while the enchantment registry is being loaded.
 *
 * <p>Why this mechanism: Fabric's {@link EnchantmentEvents#MODIFY_WITH_LOOKUP} runs once for every
 * enchantment from every data pack (vanilla, modded, world), so modded enchantments need no special
 * handling, and it edits the decoded object instead of shipping an override data pack that would
 * replace other packs' changes to the same file. Fabric also strips the known-pack info from
 * modified entries, so the server sends them to clients in full instead of letting the client use
 * its own copy of the vanilla data. The catch is that the registry is only built when a world
 * loads; these settings need a world/server restart to change.
 */
public final class DefinitionModifier {
	private static final AtomicInteger MODIFIED = new AtomicInteger();
	private static volatile ConfigData applied = ConfigData.EMPTY;

	private DefinitionModifier() { }

	public static void register() {
		DynamicRegistrySetupCallback.EVENT.register(view -> {
			// Only fires on the logical server. Re-read the file so every world load sees the latest edits.
			if (view.getOptional(Registries.ENCHANTMENT).isPresent()) {
				ConfigManager.reloadFromDisk();
				applied = ConfigManager.get();
				DataPackDefaults.clear();
				MODIFIED.set(0);
			}
		});
		EnchantmentEvents.MODIFY_WITH_LOOKUP.register(DefinitionModifier::modify);
	}

	/** The config snapshot the current registry was built with; definition edits after it need a restart. */
	public static ConfigData appliedConfig() {
		return applied;
	}

	/** Number of enchantments whose definition was changed in the last registry load. */
	public static int modifiedCount() {
		return MODIFIED.get();
	}

	private static void modify(ResourceKey<Enchantment> key, Enchantment.Builder builder, ResourceSource source, HolderGetter.Provider lookup) {
		Identifier id = key.identifier();
		EnchantmentBuilderAccessor accessor = (EnchantmentBuilderAccessor) builder;
		Enchantment.EnchantmentDefinition original = accessor.enchanmentconfig$getDefinition();
		DataPackDefaults.record(id, original.maxLevel(), original.weight());

		EnchantmentSettings settings = ConfigManager.get().get(id);
		if (settings == null || !settings.changesDefinition()) {
			return;
		}

		int maxLevel = settings.maxLevel() != null ? settings.maxLevel() : original.maxLevel();
		int weight = settings.weight() != null ? settings.weight() : original.weight();
		if (maxLevel == original.maxLevel() && weight == original.weight()) {
			// Leave untouched entries alone so they keep their known-pack info and sync cheaply.
			return;
		}

		accessor.enchanmentconfig$setDefinition(new Enchantment.EnchantmentDefinition(
				original.supportedItems(), original.primaryItems(), weight, maxLevel,
				original.minCost(), original.maxCost(), original.anvilCost(), original.slots()));
		// Fabric only keeps the builder's result if a builder method was called; the field setter
		// above is not one, so re-set the unchanged exclusive set to flag the builder as modified.
		builder.exclusiveWith(accessor.enchanmentconfig$getExclusiveSet());
		MODIFIED.incrementAndGet();
	}
}
