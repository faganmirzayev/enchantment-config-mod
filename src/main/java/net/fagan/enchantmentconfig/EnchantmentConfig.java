package net.fagan.enchantmentconfig;

import java.nio.file.Files;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fagan.enchantmentconfig.apply.AcquisitionTagFilter;
import net.fagan.enchantmentconfig.apply.DataPackDefaults;
import net.fagan.enchantmentconfig.apply.DefinitionModifier;
import net.fagan.enchantmentconfig.apply.EnchantabilityRules;
import net.fagan.enchantmentconfig.apply.ExistingItemRules;
import net.fagan.enchantmentconfig.apply.SupportedItemRules;
import net.fagan.enchantmentconfig.command.EnchConfigCommand;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantmentSources;
import net.fagan.enchantmentconfig.network.ConfigSync;
import net.fagan.enchantmentconfig.network.EnchantPreview;

/** Common entrypoint: wires config loading, the appliers and the command into the server lifecycle. */
public class EnchantmentConfig implements ModInitializer {
	public static final String MOD_ID = "enchanmentconfig";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		// The config is (re)read when the enchantment registry starts loading (see DefinitionModifier)
		// and at the start of every data-pack reload, so /reload also picks up file edits.
		DefinitionModifier.register();
		SupportedItemRules.register();
		ConfigSync.register();
		EnchantPreview.register();
		EnchantabilityRules.register();
		ExistingItemRules.register();
		ServerLifecycleEvents.START_DATA_PACK_RELOAD.register((server, resources) -> {
			ConfigManager.reloadFromDisk();
			// A file deleted while the server runs is regenerated right away with the data pack defaults,
			// so "delete and reload" resets the config instead of leaving no file until the next restart.
			if (!Files.exists(ConfigManager.path())) {
				ConfigManager.addMissing(DataPackDefaults.all());
			}
		});
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			ConfigManager.addMissing(DataPackDefaults.all());
			logSummary();
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ConfigManager.clear());
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> EnchConfigCommand.register(dispatcher));
	}

	private static void logSummary() {
		if (!ConfigManager.isFileWritable()) {
			LOGGER.warn("Enchantment Config: {} will not be written: {}", ConfigManager.path(), ConfigManager.readOnlyReason());
		}

		ConfigData config = ConfigManager.get();
		long unknown = config.enchantments().keySet().stream().filter(id -> DataPackDefaults.get(id) == null).count();
		LOGGER.info("Enchantment Config applied: {} definitions changed, {} disabled ({} tag entries removed), no_conflicts={}, {} config entries for enchantments that are not loaded, {}, {}",
				DefinitionModifier.modifiedCount(), config.disabledIds().size(), AcquisitionTagFilter.lastRemovedCount(),
				config.noConflicts(), unknown, config.anvil(), config.grindstone());
		LOGGER.info("Enchantment Config: {}, existing_items={}, {} enchantability overrides", config.enchantingTable(), config.existingItems(),
				config.enchantability().materials().size() + config.enchantability().items().size());
		long sourceLimited = config.enchantments().values().stream().filter(s -> !s.sources().equals(EnchantmentSources.ALL) || s.tradeMaxLevel() != null).count();
		LOGGER.info("Enchantment Config: {}, {}, {}, {} enchantments with source or trade-level limits",
				config.villagerTrades(), config.loot(), config.mobEquipment(), sourceLimited);
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
