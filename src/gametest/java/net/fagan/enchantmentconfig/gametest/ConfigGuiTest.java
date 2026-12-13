package net.fagan.enchantmentconfig.gametest;

import static net.fagan.enchantmentconfig.gametest.TestSupport.check;
import static net.fagan.enchantmentconfig.gametest.TestSupport.mc;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

import dev.isxander.yacl3.api.ButtonOption;
import dev.isxander.yacl3.api.ListOption;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.gui.YACLScreen;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.client.gui.ConfigCommandSender;
import net.fagan.enchantmentconfig.client.gui.EnchantmentFilter;
import net.fagan.enchantmentconfig.client.gui.EnchantmentInfo;
import net.fagan.enchantmentconfig.client.gui.EnchantmentListScreen;
import net.fagan.enchantmentconfig.client.gui.yacl.EnchantmentScreenFactory;
import net.fagan.enchantmentconfig.client.gui.yacl.GlobalScreenFactory;
import net.fagan.enchantmentconfig.config.AnvilSettings;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.config.LootCategory;
import net.fagan.enchantmentconfig.network.ConfigSyncPayload;

/**
 * The config GUI against a dedicated server: list, search and filters, read-only for non-ops, and
 * edits made through the YACL screens (save, per-setting, per-enchantment and global resets)
 * reaching the server's config and coming back through the sync.
 */
public class ConfigGuiTest implements FabricClientGameTest {
	private static final Identifier SHARPNESS = mc("sharpness");

	@Override
	public void runTest(ClientGameTestContext context) {
		TestSupport.deleteConfigFiles();

		try (TestDedicatedServerContext server = context.worldBuilder().createServer();
				TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForClientboundPackets();
			String name = server.computeOnServer(s -> connection.getServerPlayer().nameAndId().name());

			ConfigSyncPayload.DataPackValues defaults = context.computeOnClient(mc -> ClientSyncedConfig.defaults(SHARPNESS));
			check(defaults != null && defaults.maxLevel() == 5 && defaults.weight() == 10, "data pack defaults are synced (sharpness 5 / 10)");

			listAndFilters(context);
			readOnlyForNonOps(context);

			server.runCommand("op " + name);
			context.waitFor(mc -> ConfigCommandSender.canEdit(), 100);
			check(true, "client sees edit permission after /op");
			editsThroughScreens(context, server, connection);

			server.runCommand("deop " + name);
			context.waitFor(mc -> !ConfigCommandSender.canEdit(), 100);
			check(true, "client loses edit permission after /deop");
			context.runOnClient(mc -> mc.gui.setScreen(null));
		}
		TestSupport.deleteConfigFiles();
	}

	private static void listAndFilters(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.gui.setScreen(new EnchantmentListScreen(null)));
		context.waitTick();
		List<EnchantmentInfo> all = visible(context);
		int registered = context.computeOnClient(mc -> EnchantmentInfo.load(mc.getConnection().registryAccess()).size());
		check(all.size() == registered && registered > 30, "list shows every registered enchantment (" + registered + ")");

		List<EnchantmentInfo> sharp = filtered(context, EnchantmentFilter.NONE.withQuery("sharp"));
		// Mods that add enchantments may add more matches; among the vanilla ones only Sharpness matches.
		List<EnchantmentInfo> sharpVanilla = sharp.stream().filter(i -> i.id().getNamespace().equals("minecraft")).toList();
		check(sharpVanilla.size() == 1 && sharpVanilla.getFirst().id().equals(SHARPNESS), "search 'sharp' finds only Sharpness among vanilla enchantments");
		check(filtered(context, EnchantmentFilter.NONE.withQuery("minecraft:fire_asp")).stream().anyMatch(i -> i.id().equals(mc("fire_aspect"))),
				"search matches ids");

		List<EnchantmentInfo> swords = filtered(context, EnchantmentFilter.NONE.withItemType("sword"));
		check(swords.stream().anyMatch(i -> i.id().equals(mc("sweeping_edge"))) && swords.stream().noneMatch(i -> i.id().equals(mc("protection"))),
				"item type filter Sword keeps Sweeping Edge and drops Protection");

		List<EnchantmentInfo> boots = filtered(context, EnchantmentFilter.NONE.withItemType("boots"));
		check(boots.stream().anyMatch(i -> i.id().equals(mc("feather_falling"))) && boots.stream().anyMatch(i -> i.id().equals(mc("protection")))
				&& boots.stream().noneMatch(i -> i.id().equals(mc("sharpness"))), "item type filter Boots keeps Feather Falling and Protection, drops Sharpness");

		String vanillaMod = all.stream().filter(i -> i.id().equals(SHARPNESS)).findFirst().orElseThrow().modName();
		long vanillaCount = all.stream().filter(i -> i.id().getNamespace().equals("minecraft")).count();
		check(filtered(context, EnchantmentFilter.NONE.withMod(vanillaMod)).size() == vanillaCount, "mod filter '" + vanillaMod + "' keeps all " + vanillaCount + " vanilla enchantments");
		check(filtered(context, EnchantmentFilter.NONE.withMod("no such mod")).isEmpty(), "mod filter with an unknown mod shows nothing");
		check(filtered(context, new EnchantmentFilter("edge", vanillaMod, "sword")).size() == 1, "search and filters combine");
	}

	private static void readOnlyForNonOps(ClientGameTestContext context) {
		check(!context.computeOnClient(mc -> ConfigCommandSender.canEdit()), "non-op cannot edit");
		openEnchantment(context, SHARPNESS);
		check(context.computeOnClient(mc -> allOptions(screen(mc)).stream().noneMatch(Option::available)),
				"every option on the enchantment screen is read-only for a non-op");
		context.runOnClient(mc -> mc.gui.setScreen(GlobalScreenFactory.create(null)));
		context.waitTick();
		check(context.computeOnClient(mc -> allOptions(screen(mc)).stream().noneMatch(Option::available)),
				"every option on the global screen is read-only for a non-op");
		check(context.computeOnClient(mc -> option(screen(mc), "Too expensive cap").description().text().getString().contains("Default: 40")),
				"tooltip shows the vanilla default next to the current value");
	}

	private static void editsThroughScreens(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		// Disable, max level, weight, a new conflict and a removed data pack conflict, in one save.
		openEnchantment(context, SHARPNESS);
		context.runOnClient(mc -> {
			YACLScreen screen = screen(mc);
			check(allOptions(screen).stream().allMatch(Option::available), "options are editable for an op");
			Function<String, Option<Object>> find = n -> option(screen, n);
			find.apply("Enabled").requestSet(false);
			find.apply("Max level").requestSet(7);
			find.apply("Weight").requestSet(3);
			listOption(screen, "Extra conflicts").requestSet(List.of("minecraft:mending"));
			listOption(screen, "Removed conflicts").requestSet(List.of("minecraft:smite"));
			screen.finishOrSave();
		});
		EnchantmentSettings saved = waitForServer(context, server, connection,
				s -> s != null && !s.enabled() && Integer.valueOf(7).equals(s.maxLevel()) && Integer.valueOf(3).equals(s.weight())
						&& s.conflictsAdd().contains(mc("mending")) && s.conflictsRemove().contains(mc("smite")));
		check(saved != null, "save sends enabled=false, max_level=7, weight=3, +mending, -smite and the server applies them");
		context.waitFor(mc -> ClientSyncedConfig.get().equals(ConfigManager.get()), 200);
		context.waitFor(mc -> mc.gui.screen() instanceof YACLScreen s
				&& option(s, "Max level").description().text().getString().contains("restart pending"), 100);
		check(context.computeOnClient(mc -> Integer.valueOf(7).equals(option(screen(mc), "Max level").pendingValue())
				&& Boolean.FALSE.equals(option(screen(mc), "Enabled").pendingValue())),
				"screen rebuilt from the synced config, and max level notes the pending restart");

		// Taking the conflict out again: mending is not a data pack conflict, so it must end up not conflicting.
		context.runOnClient(mc -> {
			listOption(screen(mc), "Extra conflicts").requestSet(List.of());
			screen(mc).finishOrSave();
		});
		saved = waitForServer(context, server, connection, s -> s != null && !s.conflictsAdd().contains(mc("mending")));
		check(saved != null && !saved.conflictsAdd().contains(mc("mending")), "removing an extra conflict in the GUI removes it on the server");

		// Per-setting reset: YACL's reset arrow, then save.
		context.waitFor(mc -> mc.gui.screen() instanceof YACLScreen s && !option(s, "Weight").pendingValue().equals(10), 100);
		context.runOnClient(mc -> {
			option(screen(mc), "Weight").requestSetDefault();
			screen(mc).finishOrSave();
		});
		saved = waitForServer(context, server, connection, s -> s != null && Integer.valueOf(10).equals(s.weight()));
		check(saved != null && Integer.valueOf(7).equals(saved.maxLevel()), "per-setting reset restores weight 10 and leaves max level alone");

		// Per-enchantment reset: the button sends /enchconfig reset.
		context.waitFor(mc -> mc.gui.screen() instanceof YACLScreen, 100);
		context.runOnClient(mc -> {
			ButtonOption reset = (ButtonOption) (Object) option(screen(mc), "Reset this enchantment");
			reset.action().accept(screen(mc), reset);
		});
		saved = waitForServer(context, server, connection, s -> s != null && s.enabled() && s.conflictsAdd().isEmpty() && s.conflictsRemove().isEmpty()
				&& Integer.valueOf(5).equals(s.maxLevel()) && Integer.valueOf(10).equals(s.weight()));
		check(saved != null, "reset button restores every sharpness setting to its data pack value");

		// Global settings, then "reset everything".
		context.runOnClient(mc -> mc.gui.setScreen(GlobalScreenFactory.create(null)));
		context.waitTick();
		context.runOnClient(mc -> {
			option(screen(mc), "Too expensive cap").requestSet(50);
			option(screen(mc), "Chests: enchant chance").requestSet(0.5);
			screen(mc).finishOrSave();
		});
		connection.waitForServerboundPackets();
		context.waitFor(mc -> ConfigManager.get().anvil().tooExpensiveCap() == 50, 100);
		check(server.computeOnServer(s -> ConfigManager.get().anvil().tooExpensiveCap() == 50
				&& ConfigManager.get().loot().get(LootCategory.CHESTS).enchantChance() == 0.5),
				"global screen sets anvil.too_expensive_cap 50 and loot chests.enchant_chance 0.5");

		context.runOnClient(mc -> ConfigCommandSender.resetAll());
		connection.waitForServerboundPackets();
		context.waitFor(mc -> ConfigManager.get().anvil().tooExpensiveCap() == AnvilSettings.VANILLA_CAP, 200);
		check(server.computeOnServer(s -> ConfigManager.get().anvil().equals(ConfigData.EMPTY.anvil()) && ConfigManager.get().loot().equals(ConfigData.EMPTY.loot())),
				"reset everything restores the global sections");
	}

	private static EnchantmentSettings waitForServer(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
			Predicate<EnchantmentSettings> done) {
		connection.waitForServerboundPackets();
		context.waitFor(mc -> done.test(ConfigManager.get().get(SHARPNESS)), 200);
		connection.waitForClientboundPackets();
		return server.computeOnServer(s -> ConfigManager.get().get(SHARPNESS));
	}

	private static void openEnchantment(ClientGameTestContext context, Identifier id) {
		context.runOnClient(mc -> {
			EnchantmentInfo info = EnchantmentInfo.load(mc.getConnection().registryAccess()).stream()
					.filter(i -> i.id().equals(id)).findFirst().orElseThrow();
			mc.gui.setScreen(EnchantmentScreenFactory.create(null, info));
		});
		context.waitTick();
	}

	private static List<EnchantmentInfo> visible(ClientGameTestContext context) {
		return context.computeOnClient(mc -> ((EnchantmentListScreen) mc.gui.screen()).visibleForTesting());
	}

	private static List<EnchantmentInfo> filtered(ClientGameTestContext context, EnchantmentFilter filter) {
		context.runOnClient(mc -> ((EnchantmentListScreen) mc.gui.screen()).setFilterForTesting(filter));
		return visible(context);
	}

	private static YACLScreen screen(Minecraft mc) {
		return (YACLScreen) mc.gui.screen();
	}

	private static List<Option<?>> allOptions(YACLScreen screen) {
		return screen.config.categories().stream()
				.flatMap(category -> category.groups().stream())
				.<Option<?>>flatMap(group -> group instanceof ListOption<?> list ? Stream.of(list) : group.options().stream())
				.toList();
	}

	@SuppressWarnings("unchecked")
	private static Option<Object> option(YACLScreen screen, String name) {
		return (Option<Object>) allOptions(screen).stream().filter(o -> o.name().getString().equals(name)).findFirst()
				.orElseThrow(() -> new AssertionError("no option named " + name));
	}

	@SuppressWarnings("unchecked")
	private static ListOption<String> listOption(YACLScreen screen, String name) {
		for (var category : screen.config.categories()) {
			for (OptionGroup group : category.groups()) {
				if (group instanceof ListOption<?> list && group.name().getString().equals(name)) {
					return (ListOption<String>) list;
				}
			}
		}
		throw new AssertionError("no list named " + name);
	}
}
