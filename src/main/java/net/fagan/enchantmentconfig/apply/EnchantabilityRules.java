package net.fagan.enchantmentconfig.apply;

import java.util.concurrent.atomic.AtomicInteger;

import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantable;
import net.minecraft.world.item.enchantment.Repairable;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EffectiveConfig;
import net.fagan.enchantmentconfig.config.EnchantabilitySettings;

/**
 * Applies {@code enchantability} by changing items' default {@code enchantable} component.
 *
 * <p>In 26.4 default item components are rebuilt from scratch whenever data packs load (world load,
 * {@code /reload}) and when a client joins a server, and Fabric's
 * {@link DefaultItemComponentEvents#MODIFY} runs after each rebuild. So a change applies with the
 * next data-pack reload, and an all-vanilla config leaves vanilla components behind.
 *
 * <p>Default components are global to the JVM: in singleplayer the integrated server and the client
 * share one item registry. Whenever a logical server runs in this JVM its own snapshot is used, on
 * any thread, so the client's rebuild cannot undo the server's. A client connected to a remote server
 * uses the copy that server synced.
 */
public final class EnchantabilityRules {
	private EnchantabilityRules() { }

	public static void register() {
		DefaultItemComponentEvents.MODIFY.register(context -> {
			ConfigData config = ConfigManager.isActive() ? ConfigManager.get() : EffectiveConfig.get();
			EnchantabilitySettings settings = config.enchantability();
			if (settings.isEmpty()) {
				return;
			}

			AtomicInteger changed = new AtomicInteger();
			context.modify(item -> valueFor(settings, item) != null, (builder, item) -> {
				int value = valueFor(settings, item);
				builder.set(DataComponents.ENCHANTABLE, value > 0 ? new Enchantable(value) : null);
				changed.incrementAndGet();
			});
			EnchantmentConfig.LOGGER.debug("Enchantment Config: changed the enchantability of {} item(s)", changed.get());
		});
	}

	private static @Nullable Integer valueFor(EnchantabilitySettings settings, Item item) {
		Identifier id = BuiltInRegistries.ITEM.getKey(item);
		return settings.valueFor(id, repairTag(item));
	}

	/** The item tag the item is repaired with, which identifies its material; null if none. */
	public static @Nullable Identifier repairTag(Item item) {
		Repairable repairable = item.components().get(DataComponents.REPAIRABLE);
		return repairable == null ? null : repairable.items().unwrapKey().map(tag -> tag.location()).orElse(null);
	}
}
