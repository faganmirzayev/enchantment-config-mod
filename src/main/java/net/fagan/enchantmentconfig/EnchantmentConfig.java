package net.fagan.enchantmentconfig;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fagan.enchantmentconfig.apply.AcquisitionTagFilter;
import net.fagan.enchantmentconfig.apply.DataPackDefaults;
import net.fagan.enchantmentconfig.apply.DefinitionModifier;
import net.fagan.enchantmentconfig.apply.SupportedItemRules;
import net.fagan.enchantmentconfig.command.EnchConfigCommand;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;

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
		ServerLifecycleEvents.START_DATA_PACK_RELOAD.register((server, resources) -> ConfigManager.reloadFromDisk());
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			ConfigManager.addMissing(DataPackDefaults.all());
			logSummary();
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ConfigManager.clear());
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> EnchConfigCommand.register(dispatcher));
	}

	private static void logSummary() {
		if (!ConfigManager.isFileWritable()) {
			LOGGER.warn("Enchantment Config: {} is malformed, so vanilla behavior is active; fix it and run /enchconfig reload", ConfigManager.path());
			return;
		}

		ConfigData config = ConfigManager.get();
		long unknown = config.enchantments().keySet().stream().filter(id -> DataPackDefaults.get(id) == null).count();
		LOGGER.info("Enchantment Config applied: {} definitions changed, {} disabled ({} tag entries removed), no_conflicts={}, {} config entries for enchantments that are not loaded",
				DefinitionModifier.modifiedCount(), config.disabledIds().size(), AcquisitionTagFilter.lastRemovedCount(),
				config.noConflicts(), unknown);
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
