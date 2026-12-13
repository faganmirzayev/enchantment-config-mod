package net.fagan.enchantmentconfig.gametest;

import static net.fagan.enchantmentconfig.gametest.TestSupport.check;
import static net.fagan.enchantmentconfig.gametest.TestSupport.enchantment;

import java.util.Comparator;
import java.util.List;

import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.item.v1.EnchantingContext;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.apply.DataPackDefaults;
import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.config.ConfigManager;

/**
 * Compatibility with mods that add enchantments. It finds every enchantment outside the
 * {@code minecraft} namespace and checks that each one gets a config entry, and that one of them can
 * be disabled, re-levelled, given conflicts and new items. With no such mod installed (the normal
 * development setup) it only logs that it was skipped; the Phase 8 compatibility runs put
 * enchantment mods into the test run's mods folder.
 */
public class ModdedEnchantmentsTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		TestSupport.deleteConfigFiles();
		TestWorldSave save;
		Identifier target;
		int originalMax;

		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForClientboundPackets();
			save = sp.getWorldSave();

			List<Identifier> modded = server.computeOnServer(s -> s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElementIds()
					.map(ResourceKey::identifier)
					.filter(id -> !id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE))
					.sorted(Comparator.comparing(Identifier::toString))
					.toList());
			if (modded.isEmpty()) {
				EnchantmentConfig.LOGGER.info("[gametest] SKIP: ModdedEnchantmentsTest (no mod adds enchantments in this run)");
				return;
			}
			List<String> namespaces = modded.stream().map(Identifier::getNamespace).distinct().toList();
			EnchantmentConfig.LOGGER.info("[gametest] ModdedEnchantmentsTest: {} modded enchantments from {}", modded.size(), namespaces);

			// --- every modded enchantment is seen and documented ---
			JsonObject file = TestSupport.readConfigJson().getAsJsonObject("enchantments");
			List<Identifier> missingEntry = modded.stream().filter(id -> !file.has(id.toString())).toList();
			check(missingEntry.isEmpty(), "every one of " + modded.size() + " modded enchantments has a generated config entry (missing: " + missingEntry + ")");
			List<Identifier> missingDefaults = modded.stream().filter(id -> DataPackDefaults.get(id) == null).toList();
			check(missingDefaults.isEmpty(), "data pack defaults were recorded for every modded enchantment (missing: " + missingDefaults + ")");
			int total = server.computeOnServer(s -> (int) s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElementIds().count());
			check(ConfigManager.get().enchantments().size() == total, "config has one entry per registered enchantment (" + total + ")");
			check(context.computeOnClient(mc -> ClientSyncedConfig.get()).equals(ConfigManager.get()),
					"the client copy equals the server config with modded entries");

			// Prefer an enchantment the table offers, so disabling it has a visible effect.
			target = modded.stream()
					.filter(id -> server.computeOnServer(s -> holder(s.registryAccess(), id).is(EnchantmentTags.IN_ENCHANTING_TABLE)))
					.findFirst().orElse(modded.getFirst());
			Identifier chosen = target;
			EnchantmentConfig.LOGGER.info("[gametest] ModdedEnchantmentsTest: testing with {}", chosen);
			originalMax = server.computeOnServer(s -> holder(s.registryAccess(), chosen).value().getMaxLevel());

			// --- disable: leaves the acquisition tags on both sides ---
			boolean inTable = server.computeOnServer(s -> holder(s.registryAccess(), chosen).is(EnchantmentTags.IN_ENCHANTING_TABLE));
			server.runCommand("enchconfig set " + chosen + " enabled false");
			server.waitFor(s -> !holder(s.registryAccess(), chosen).is(EnchantmentTags.IN_ENCHANTING_TABLE)
					&& ConfigManager.get().disabledIds().contains(chosen), 600);
			check(true, "server: disabled " + chosen + (inTable ? " left #in_enchanting_table" : " (was not in the table tag)"));
			context.waitFor(mc -> !holder(mc.level.registryAccess(), chosen).is(EnchantmentTags.IN_ENCHANTING_TABLE), 600);
			check(true, "client: synced tags agree for " + chosen);
			server.runCommand("enchconfig set " + chosen + " enabled true");

			// --- conflicts with a vanilla enchantment, both directions ---
			server.runCommand("enchconfig set " + chosen + " conflicts_add minecraft:unbreaking");
			check(!server.computeOnServer(s -> Enchantment.areCompatible(holder(s.registryAccess(), chosen),
					enchantment(s.registryAccess(), Enchantments.UNBREAKING))), "conflicts_add: " + chosen + " now conflicts with unbreaking");
			check(!server.computeOnServer(s -> Enchantment.areCompatible(enchantment(s.registryAccess(), Enchantments.UNBREAKING),
					holder(s.registryAccess(), chosen))), "the conflict applies in both directions");
			server.runCommand("enchconfig set " + chosen + " conflicts_remove minecraft:unbreaking");

			// --- supported items ---
			server.runCommand("enchconfig set " + chosen + " supported_items_add minecraft:stick");
			check(server.computeOnServer(s -> new ItemStack(Items.STICK).canBeEnchantedWith(holder(s.registryAccess(), chosen), EnchantingContext.ACCEPTABLE)),
					"supported_items_add: " + chosen + " accepts a stick on the anvil");

			// --- presets build and apply with modded enchantments ---
			for (String preset : List.of("overpowered", "hardcore", "balanced", "vanilla")) {
				server.runCommand("enchconfig preset apply " + preset);
			}
			check(ConfigManager.isFileWritable() && ConfigManager.get().enchantments().size() == total,
					"all built-in presets apply with modded enchantments loaded (vanilla preset leaves " + total + " entries)");
			check(context.computeOnClient(mc -> ClientSyncedConfig.get()).equals(ConfigManager.get()), "client is in sync after the presets");

			// --- max level and weight, applied on restart ---
			int newMax = Math.min(255, originalMax + 2);
			server.runCommand("enchconfig set " + chosen + " max_level " + newMax);
			server.runCommand("enchconfig set " + chosen + " weight 7");
		}

		Identifier chosen = target;
		int expected = Math.min(255, originalMax + 2);
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForClientboundPackets();
			check(server.computeOnServer(s -> holder(s.registryAccess(), chosen).value().getMaxLevel()) == expected,
					"server: " + chosen + " max_level " + originalMax + " -> " + expected + " after restart");
			check(server.computeOnServer(s -> holder(s.registryAccess(), chosen).value().getWeight()) == 7, "server: " + chosen + " weight 7 after restart");
			check(context.computeOnClient(mc -> holder(mc.level.registryAccess(), chosen).value().getMaxLevel()) == expected,
					"client: synced registry has the new max level of " + chosen);
		}

		TestSupport.deleteConfigFiles();
	}

	private static Holder<Enchantment> holder(RegistryAccess access, Identifier id) {
		return access.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(ResourceKey.create(Registries.ENCHANTMENT, id));
	}
}
