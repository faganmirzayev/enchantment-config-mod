package net.fagan.enchantmentconfig.gametest;

import static net.fagan.enchantmentconfig.gametest.TestSupport.check;
import static net.fagan.enchantmentconfig.gametest.TestSupport.enchantment;
import static net.fagan.enchantmentconfig.gametest.TestSupport.mc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Unit;
import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.providers.EnchantmentProvider;
import net.minecraft.world.item.enchantment.providers.VanillaEnchantmentProviders;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.item.trading.VillagerTrades;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction;
import net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.SetEnchantmentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import net.minecraft.world.phys.Vec3;

import net.fagan.enchantmentconfig.client.ClientSyncedConfig;
import net.fagan.enchantmentconfig.config.AcquisitionSource;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.ConfigManager;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.config.EnchantmentSources;
import net.fagan.enchantmentconfig.config.ExistingItemPolicy;
import net.fagan.enchantmentconfig.config.LootCategory;
import net.fagan.enchantmentconfig.config.LootSettings;
import net.fagan.enchantmentconfig.config.MobEquipmentSettings;
import net.fagan.enchantmentconfig.config.TradeSettings;

/**
 * Phase 5 in singleplayer: villager trades, loot, mob gear and the per-source switches, including the
 * enchantments vanilla data names directly (which the phase 1 tag filter cannot reach).
 *
 * <p>Loot is tested with small tables built here that use the same vanilla functions and table types
 * as the real data (for example a chest table whose book gets {@code enchant_randomly} with
 * {@code options: minecraft:swift_sneak}, as the ancient city has), rolled hundreds of times.
 * Trades roll the real {@code librarian/1} trade from the registry; mob gear runs vanilla's own
 * spawn enchanting on a zombie.
 */
public class AcquisitionSourcesTest implements FabricClientGameTest {
	private static final int ROLLS = 300;

	@Override
	public void runTest(ClientGameTestContext context) {
		TestSupport.deleteConfigFiles();
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForClientboundPackets();

			generatedFile();
			loot(server);
			trades(server);
			existingOffers(server);
			mobEquipment(server);
			commandsAndSync(context, sp, server);
			malformedValues(server);
		}
		TestSupport.deleteConfigFiles();
	}

	private static void generatedFile() {
		JsonObject root = TestSupport.readConfigJson();
		JsonObject trades = root.getAsJsonObject("villager_trades");
		check(trades.get("book_price_multiplier").getAsDouble() == 1.0 && trades.get("book_min_price").getAsInt() == 1
				&& trades.get("book_max_price").getAsInt() == 64, "generated villager_trades section is vanilla: " + trades);
		JsonObject loot = root.getAsJsonObject("loot");
		check(loot.keySet().containsAll(List.of("chests", "fishing", "mob_drops", "other"))
				&& loot.getAsJsonObject("fishing").get("enchant_chance").getAsDouble() == 1.0
				&& loot.getAsJsonObject("chests").get("level_multiplier").getAsDouble() == 1.0, "generated loot section is vanilla: " + loot);
		JsonObject mobs = root.getAsJsonObject("mob_equipment");
		check(mobs.get("weapon_chance").getAsDouble() == 0.25 && mobs.get("armor_chance").getAsDouble() == 0.5
				&& mobs.get("scale_with_difficulty").getAsBoolean() && mobs.get("min_power").getAsInt() == 5
				&& mobs.get("max_power").getAsInt() == 22, "generated mob_equipment section is vanilla: " + mobs);
		JsonObject mending = root.getAsJsonObject("enchantments").getAsJsonObject("minecraft:mending");
		check(mending.get("trade_max_level").isJsonNull() && mending.getAsJsonObject("sources").get("villager_trades").getAsBoolean()
				&& mending.getAsJsonObject("sources").get("loot").getAsBoolean()
				&& mending.getAsJsonObject("sources").get("mob_equipment").getAsBoolean(), "generated enchantment entries allow every source: " + mending);
	}

	// --- loot ---

	private static void loot(TestServerContext server) {
		// Directly named enchantments (not reachable through tags): swift_sneak via enchant_randomly, wind_burst via set_enchantments.
		check(countWith(server, Enchantments.SWIFT_SNEAK, randomBook(Enchantments.SWIFT_SNEAK), LootContextParamSets.CHEST) == ROLLS,
				"baseline: a chest book with options swift_sneak always gets swift_sneak");
		check(countWith(server, Enchantments.WIND_BURST, setBook(Enchantments.WIND_BURST), LootContextParamSets.CHEST) == ROLLS,
				"baseline: a chest book with set_enchantments wind_burst always gets wind_burst");
		update(server, c -> withSettings(c, Enchantments.SWIFT_SNEAK, s -> s.withEnabled(false)));
		update(server, c -> withSettings(c, Enchantments.WIND_BURST, s -> s.withEnabled(false)));
		check(countWith(server, Enchantments.SWIFT_SNEAK, randomBook(Enchantments.SWIFT_SNEAK), LootContextParamSets.CHEST) == 0,
				"disabled swift_sneak no longer comes from a loot table that names it directly");
		check(countWith(server, Enchantments.WIND_BURST, setBook(Enchantments.WIND_BURST), LootContextParamSets.CHEST) == 0,
				"disabled wind_burst is taken off again after set_enchantments");
		check(server.computeOnServer(s -> rollReal(s, mc("chests/ancient_city"), 400).stream()
				.noneMatch(stack -> has(stack, Enchantments.SWIFT_SNEAK))), "400 rolls of the real chests/ancient_city table give no disabled swift_sneak");
		update(server, c -> withSettings(c, Enchantments.SWIFT_SNEAK, s -> s.withEnabled(true)));
		update(server, c -> withSettings(c, Enchantments.WIND_BURST, s -> s.withEnabled(true)));

		// sources.loot=false: gone from loot, still offered by trades.
		update(server, c -> withSettings(c, Enchantments.SWIFT_SNEAK, s -> s.withSource(AcquisitionSource.LOOT, false)));
		check(countWith(server, Enchantments.SWIFT_SNEAK, randomBook(Enchantments.SWIFT_SNEAK), LootContextParamSets.CHEST) == 0,
				"sources.loot=false keeps swift_sneak out of chest loot");
		check(countWith(server, Enchantments.SWIFT_SNEAK, randomBook(Enchantments.SWIFT_SNEAK), LootContextParamSets.EQUIPMENT) == ROLLS,
				"sources.loot=false does not affect mob equipment tables");
		update(server, c -> withSettings(c, Enchantments.SWIFT_SNEAK, s -> s.withSource(AcquisitionSource.LOOT, true)));

		// enchant_chance per category: chests 0 stops enchanting chest loot, fishing is untouched; 0.5 is about half.
		update(server, c -> c.withLoot(c.loot().with(LootCategory.CHESTS, new LootSettings.Category(0.0, 1.0))));
		check(countEnchanted(server, LootContextParamSets.CHEST) == 0, "loot.chests.enchant_chance=0: no chest book is enchanted");
		check(countEnchanted(server, LootContextParamSets.FISHING) == ROLLS, "fishing books are still always enchanted");
		update(server, c -> c.withLoot(c.loot().with(LootCategory.CHESTS, new LootSettings.Category(0.5, 1.0))));
		int half = countEnchanted(server, LootContextParamSets.CHEST);
		check(half > ROLLS * 0.35 && half < ROLLS * 0.65, "loot.chests.enchant_chance=0.5 enchants about half: " + half + "/" + ROLLS);
		update(server, c -> c.withLoot(c.loot().with(LootCategory.CHESTS, LootSettings.Category.VANILLA)
				.with(LootCategory.FISHING, new LootSettings.Category(0.0, 1.0))));
		check(countEnchanted(server, LootContextParamSets.FISHING) == 0 && countEnchanted(server, LootContextParamSets.CHEST) == ROLLS,
				"loot.fishing.enchant_chance=0 only affects fishing tables");
		check(countEnchanted(server, LootContextParamSets.ENTITY) == ROLLS, "mob_drops tables are their own category");
		update(server, c -> c.withLoot(LootSettings.VANILLA));

		// level_multiplier: enchant_randomly levels (sharpness 1..5) and enchant_with_levels power.
		List<Integer> baseline = levels(server, randomBook(Enchantments.SHARPNESS), Enchantments.SHARPNESS);
		check(baseline.contains(1) && baseline.contains(5), "baseline sharpness book levels span 1..5");
		update(server, c -> c.withLoot(c.loot().with(LootCategory.CHESTS, new LootSettings.Category(1.0, 0.1))));
		check(levels(server, randomBook(Enchantments.SHARPNESS), Enchantments.SHARPNESS).stream().allMatch(l -> l == 1),
				"loot.chests.level_multiplier=0.1 turns every rolled sharpness level into 1");
		double lowPower = averageTotalLevel(server);
		update(server, c -> c.withLoot(c.loot().with(LootCategory.CHESTS, new LootSettings.Category(1.0, 10.0))));
		check(levels(server, randomBook(Enchantments.SHARPNESS), Enchantments.SHARPNESS).stream().allMatch(l -> l == 5),
				"loot.chests.level_multiplier=10 rolls sharpness 5 every time and never above its max level");
		double highPower = averageTotalLevel(server);
		check(highPower > lowPower * 1.3, "enchant_with_levels power scales: average total level " + lowPower + " at x0.1, " + highPower + " at x10");
		update(server, c -> c.withLoot(LootSettings.VANILLA));
	}

	// --- trades ---

	private static void trades(TestServerContext server) {
		List<MerchantOffer> baseline = server.computeOnServer(s -> librarianOffers(s, 400));
		check(baseline.stream().anyMatch(o -> has(o.getResult(), Enchantments.MENDING)), "baseline: librarian trades include mending books");
		check(baseline.stream().allMatch(o -> o.getBaseCostA().getCount() >= 1 && o.getBaseCostA().getCount() <= 64),
				"baseline: librarian book prices are 1..64 emeralds");

		// enabled=false is enforced at roll time now, without waiting for the tag reload.
		update(server, c -> withSettings(c, Enchantments.MENDING, s -> s.withSource(AcquisitionSource.VILLAGER_TRADES, false)));
		check(server.computeOnServer(s -> librarianOffers(s, 400)).stream().noneMatch(o -> has(o.getResult(), Enchantments.MENDING)),
				"sources.villager_trades=false: no librarian sells mending");
		check(countWith(server, Enchantments.MENDING, randomBook(Enchantments.MENDING), LootContextParamSets.CHEST) == ROLLS,
				"... while mending still comes from loot");

		// Only sharpness may be traded: every book is sharpness. Then cap its level and fix prices.
		update(server, c -> {
			ConfigData result = c;
			for (Identifier id : c.enchantments().keySet()) {
				result = result.with(id, result.get(id).withSource(AcquisitionSource.VILLAGER_TRADES, id.equals(Enchantments.SHARPNESS.identifier())));
			}
			return result;
		});
		List<MerchantOffer> sharpOnly = server.computeOnServer(s -> librarianOffers(s, ROLLS));
		check(!sharpOnly.isEmpty() && sharpOnly.stream().allMatch(o -> has(o.getResult(), Enchantments.SHARPNESS)),
				"with only sharpness tradeable, every librarian book is sharpness (" + sharpOnly.size() + " offers)");
		check(sharpOnly.stream().anyMatch(o -> level(o.getResult(), Enchantments.SHARPNESS) > 2), "baseline: traded sharpness goes above 2");
		update(server, c -> withSettings(c, Enchantments.SHARPNESS, s -> s.withTradeMaxLevel(2)));
		List<Integer> capped = server.computeOnServer(s -> librarianOffers(s, ROLLS)).stream().map(o -> level(o.getResult(), Enchantments.SHARPNESS)).toList();
		check(capped.stream().allMatch(l -> l >= 1 && l <= 2) && capped.contains(1) && capped.contains(2),
				"trade_max_level=2: traded sharpness books are level 1 or 2, both seen");

		update(server, c -> c.withVillagerTrades(new TradeSettings(0.0, 7, 64)));
		check(server.computeOnServer(s -> librarianOffers(s, 100)).stream().allMatch(o -> o.getBaseCostA().getCount() == 7),
				"book_price_multiplier=0, book_min_price=7: every book costs 7 emeralds");
		update(server, c -> c.withVillagerTrades(new TradeSettings(100.0, 1, 12)));
		List<MerchantOffer> expensive = server.computeOnServer(s -> librarianOffers(s, 100));
		check(expensive.stream().allMatch(o -> o.getBaseCostA().getCount() == 12 && o.getCostB().is(Items.BOOK)),
				"book_price_multiplier=100, book_max_price=12: every book costs 12 emeralds (plus the plain book)");
		update(server, c -> c.withVillagerTrades(new TradeSettings(0.5, 1, 64)));
		List<MerchantOffer> cheap = server.computeOnServer(s -> librarianOffers(s, ROLLS));
		check(average(cheap) < average(sharpOnly) * 0.7, "book_price_multiplier=0.5 halves prices: average " + average(cheap) + " vs " + average(sharpOnly));

		// Restore: every source on, no cap, vanilla prices.
		update(server, c -> {
			ConfigData result = c.withVillagerTrades(TradeSettings.VANILLA);
			for (Identifier id : c.enchantments().keySet()) {
				result = result.with(id, result.get(id).withSource(AcquisitionSource.VILLAGER_TRADES, true).withTradeMaxLevel(null));
			}
			return result;
		});
	}

	private static void existingOffers(TestServerContext server) {
		update(server, c -> withSettings(c, Enchantments.MENDING, s -> s.withEnabled(false)));
		check(server.computeOnServer(s -> offersAfterTrading(s)) == 2, "existing_items=leave: a villager keeps its rolled mending book trade");
		update(server, c -> c.withExistingItems(ExistingItemPolicy.STRIP));
		check(server.computeOnServer(s -> offersAfterTrading(s)) == 1, "existing_items=strip: the mending book trade is removed when trading starts");
		update(server, c -> withSettings(c.withExistingItems(ExistingItemPolicy.LEAVE), Enchantments.MENDING, s -> s.withEnabled(true)));
	}

	// --- mob gear ---

	private static void mobEquipment(TestServerContext server) {
		DifficultyInstance easy = new DifficultyInstance(Difficulty.EASY, 0, 0, 0.0F);
		check(easy.getSpecialMultiplier() == 0.0F, "precondition: easy difficulty factor is 0");
		int[] vanilla = server.computeOnServer(s -> spawnGear(s, easy, Enchantments.SHARPNESS));
		check(vanilla[0] == 0 && vanilla[1] == 0, "vanilla: at difficulty factor 0 no zombie gear is enchanted");

		update(server, c -> c.withMobEquipment(new MobEquipmentSettings(1.0, 0.0, false, 5, 22)));
		int[] always = server.computeOnServer(s -> spawnGear(s, easy, Enchantments.SHARPNESS));
		check(always[0] == ROLLS && always[1] == 0, "weapon_chance=1, armor_chance=0, scale_with_difficulty=false: every sword and no helmet enchanted");
		check(always[2] > 0, "baseline: some spawned swords get sharpness");

		update(server, c -> c.withMobEquipment(new MobEquipmentSettings(1.0, 0.0, false, 1, 1)));
		check(server.computeOnServer(s -> maxSwordLevel(s, easy)) == 1, "min_power=max_power=1: every sword enchantment is level 1");
		update(server, c -> c.withMobEquipment(new MobEquipmentSettings(1.0, 0.0, false, 40, 40)));
		check(server.computeOnServer(s -> maxSwordLevel(s, easy)) >= 3, "min_power=max_power=40: swords get level 3+ enchantments");

		update(server, c -> withSettings(c.withMobEquipment(new MobEquipmentSettings(1.0, 0.0, false, 5, 22)),
				Enchantments.SHARPNESS, s -> s.withSource(AcquisitionSource.MOB_EQUIPMENT, false)));
		int[] noSharpness = server.computeOnServer(s -> spawnGear(s, easy, Enchantments.SHARPNESS));
		check(noSharpness[2] == 0 && noSharpness[0] > ROLLS * 0.8, "sources.mob_equipment=false: no sword gets sharpness, "
				+ noSharpness[0] + "/" + ROLLS + " still enchanted with something else");
		check(!server.computeOnServer(s -> providerGives(s, Items.IRON_AXE, VanillaEnchantmentProviders.RAID_VINDICATOR, Enchantments.SHARPNESS)),
				"... and the raid vindicator provider (names sharpness directly) gives none");
		update(server, c -> withSettings(c, Enchantments.SHARPNESS, s -> s.withSource(AcquisitionSource.MOB_EQUIPMENT, true)));
		check(server.computeOnServer(s -> providerGives(s, Items.IRON_AXE, VanillaEnchantmentProviders.RAID_VINDICATOR, Enchantments.SHARPNESS)),
				"raid vindicator axe has sharpness again once allowed");

		update(server, c -> withSettings(c, Enchantments.SILK_TOUCH, s -> s.withEnabled(false)));
		check(server.computeOnServer(s -> providerGives(s, Items.DIAMOND_AXE, VanillaEnchantmentProviders.ENDERMAN_LOOT_DROP, Enchantments.SILK_TOUCH)),
				"the enderman's hidden silk-touch tool is exempt");
		update(server, c -> withSettings(c.withMobEquipment(MobEquipmentSettings.VANILLA), Enchantments.SILK_TOUCH, s -> s.withEnabled(true)));
	}

	// --- commands, sync, malformed values ---

	private static void commandsAndSync(ClientGameTestContext context, TestSingleplayerContext sp, TestServerContext server) {
		server.runCommand("enchconfig set loot fishing.level_multiplier 2.5");
		server.runCommand("enchconfig set villager_trades book_max_price 30");
		server.runCommand("enchconfig set mob_equipment armor_chance 0.75");
		server.runCommand("enchconfig set minecraft:mending trade_max_level 1");
		server.runCommand("enchconfig set minecraft:mending sources.loot false");
		ConfigData config = ConfigManager.get();
		EnchantmentSettings mending = config.get(mc("mending"));
		check(config.loot().get(LootCategory.FISHING).levelMultiplier() == 2.5 && config.villagerTrades().bookMaxPrice() == 30
				&& config.mobEquipment().armorChance() == 0.75, "commands set loot, villager_trades and mob_equipment values");
		check(mending != null && Integer.valueOf(1).equals(mending.tradeMaxLevel()) && !mending.sources().loot() && mending.sources().villagerTrades(),
				"commands set trade_max_level and sources.loot for mending");
		JsonObject file = TestSupport.readConfigJson();
		check(file.getAsJsonObject("loot").getAsJsonObject("fishing").get("level_multiplier").getAsDouble() == 2.5
				&& !file.getAsJsonObject("enchantments").getAsJsonObject("minecraft:mending").getAsJsonObject("sources").get("loot").getAsBoolean(),
				"command edits are saved to the file");
		server.runCommand("enchconfig set villager_trades book_min_price 40");
		check(ConfigManager.get().villagerTrades().bookMinPrice() == 1, "book_min_price above book_max_price is refused");
		server.runCommand("enchconfig set minecraft:mending trade_max_level 0");
		check(ConfigManager.get().get(mc("mending")).tradeMaxLevel() == null, "trade_max_level 0 removes the cap");

		sp.getConnection().waitForClientboundPackets();
		ConfigData serverConfig = ConfigManager.get();
		context.waitFor(mc -> ClientSyncedConfig.get().equals(serverConfig), 200);
		check(true, "client copy (protocol 4) equals the server config, including the new sections and fields");
		server.runCommand("enchconfig reset all");
	}

	private static void malformedValues(TestServerContext server) {
		JsonObject root = TestSupport.readConfigJson();
		JsonObject chests = new JsonObject();
		chests.addProperty("enchant_chance", 5);
		chests.addProperty("level_multiplier", "lots");
		JsonObject loot = new JsonObject();
		loot.add("chests", chests);
		root.add("loot", loot);
		JsonObject trades = new JsonObject();
		trades.addProperty("book_min_price", 50);
		trades.addProperty("book_max_price", 10);
		root.add("villager_trades", trades);
		JsonObject sources = new JsonObject();
		sources.addProperty("loot", "no");
		sources.addProperty("trades", false);
		root.getAsJsonObject("enchantments").getAsJsonObject("minecraft:mending").add("sources", sources);
		TestSupport.writeConfig(root.toString());
		server.runCommand("enchconfig reload");
		ConfigData config = ConfigManager.get();
		check(config.loot().get(LootCategory.CHESTS).enchantChance() == 1.0 && config.loot().get(LootCategory.CHESTS).levelMultiplier() == 1.0,
				"bad loot values are clamped (5 -> 1.0) or replaced by vanilla (\"lots\" -> 1.0)");
		check(config.villagerTrades().bookMinPrice() == 50 && config.villagerTrades().bookMaxPrice() == 50, "book_min_price above book_max_price raises the max");
		check(config.get(mc("mending")).sources().equals(EnchantmentSources.ALL),
				"a non-boolean source and an unknown source name are ignored (mending keeps every source)");
		check(ConfigManager.isFileWritable(), "a file with bad values is still loaded and writable");
	}

	// --- helpers (all run on the server thread) ---

	private static void update(TestServerContext server, UnaryOperator<ConfigData> change) {
		server.runOnServer(s -> {
			try {
				ConfigManager.update(change);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
	}

	private static ConfigData withSettings(ConfigData config, ResourceKey<Enchantment> key, UnaryOperator<EnchantmentSettings> edit) {
		return config.with(key.identifier(), edit.apply(config.get(key.identifier())));
	}

	private static Holder<Enchantment> holder(MinecraftServer server, ResourceKey<Enchantment> key) {
		return enchantment(server.registryAccess(), key);
	}

	private interface FunctionFactory {
		LootItemFunction.Builder create(MinecraftServer server);
	}

	private static FunctionFactory randomBook(ResourceKey<Enchantment> key) {
		return s -> EnchantRandomlyFunction.randomEnchantment().withEnchantment(holder(s, key));
	}

	private static FunctionFactory setBook(ResourceKey<Enchantment> key) {
		return s -> new SetEnchantmentsFunction.Builder().withEnchantment(holder(s, key), ContextIntProviders.exactly(1));
	}

	/** Rolls a one-book table of the given type {@link #ROLLS} times. */
	private static List<ItemStack> roll(MinecraftServer server, FunctionFactory function, ContextKeySet type) {
		ServerLevel level = server.overworld();
		LootTable table = LootTable.lootTable().setParamSet(type)
				.withPool(LootPool.lootPool().add(LootItem.lootTableItem(Items.BOOK).apply(function.create(server))))
				.build();
		LootParams.Builder params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO);
		if (type == LootContextParamSets.FISHING) {
			params.withParameter(LootContextParams.TOOL, new ItemStack(Items.FISHING_ROD));
		} else if (type == LootContextParamSets.ENTITY || type == LootContextParamSets.EQUIPMENT) {
			Zombie zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
			params.withParameter(LootContextParams.THIS_ENTITY, zombie);
			if (type == LootContextParamSets.ENTITY) {
				params.withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().generic());
			}
		}
		LootParams built = params.create(type);
		List<ItemStack> result = new ArrayList<>();
		for (int i = 0; i < ROLLS; i++) {
			result.addAll(table.getRandomItems(built));
		}
		return result;
	}

	private static int countWith(TestServerContext server, ResourceKey<Enchantment> key, FunctionFactory function, ContextKeySet type) {
		return server.computeOnServer(s -> (int) roll(s, function, type).stream().filter(stack -> has(stack, key)).count());
	}

	private static int countEnchanted(TestServerContext server, ContextKeySet type) {
		return server.computeOnServer(s -> (int) roll(s, AcquisitionSourcesTest::withLevels30, type).stream()
				.filter(stack -> !EnchantmentHelper.getEnchantmentsForCrafting(stack).isEmpty()).count());
	}

	private static LootItemFunction.Builder withLevels30(MinecraftServer server) {
		return EnchantWithLevelsFunction.enchantWithLevels(server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT), ContextIntProviders.exactly(30));
	}

	private static double averageTotalLevel(TestServerContext server) {
		return server.computeOnServer(s -> roll(s, AcquisitionSourcesTest::withLevels30, LootContextParamSets.CHEST).stream()
				.mapToInt(stack -> EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet().stream().mapToInt(e -> e.getIntValue()).sum())
				.average().orElse(0));
	}

	private static List<Integer> levels(TestServerContext server, FunctionFactory function, ResourceKey<Enchantment> key) {
		return server.computeOnServer(s -> roll(s, function, LootContextParamSets.CHEST).stream().map(stack -> level(stack, key)).toList());
	}

	private static List<ItemStack> rollReal(MinecraftServer server, Identifier table, int times) {
		ServerLevel level = server.overworld();
		LootTable loot = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, table));
		LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST);
		List<ItemStack> result = new ArrayList<>();
		for (int i = 0; i < times; i++) {
			result.addAll(loot.getRandomItems(params));
		}
		return result;
	}

	private static List<MerchantOffer> librarianOffers(MinecraftServer server, int times) {
		ServerLevel level = server.overworld();
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		VillagerTrade trade = server.registryAccess().lookupOrThrow(Registries.VILLAGER_TRADE)
				.getOrThrow(VillagerTrades.LIBRARIAN_1_EMERALD_AND_BOOK_ENCHANTED_BOOK).value();
		LootContext context = new LootContext.Builder(new LootParams.Builder(level)
				.withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
				.withParameter(LootContextParams.THIS_ENTITY, villager)
				.withParameter(LootContextParams.ADDITIONAL_COST_COMPONENT_ALLOWED, Unit.INSTANCE)
				.create(LootContextParamSets.VILLAGER_TRADE)).create(Optional.empty());
		List<MerchantOffer> offers = new ArrayList<>();
		for (int i = 0; i < times; i++) {
			MerchantOffer offer = trade.getOffer(context);
			if (offer != null) {
				offers.add(offer);
			}
		}
		return offers;
	}

	/** A villager with a mending book trade and a plain trade; returns how many offers are left after a player starts trading. */
	private static int offersAfterTrading(MinecraftServer server) {
		ServerLevel level = server.overworld();
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
		book.enchant(holder(server, Enchantments.MENDING), 1);
		MerchantOffers offers = new MerchantOffers();
		offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 10), book, 12, 1, 0.2F));
		offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 1), new ItemStack(Items.BREAD), 12, 1, 0.2F));
		villager.setOffers(offers);
		ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
		villager.setTradingPlayer(player);
		villager.setTradingPlayer(null);
		return villager.getOffers().size();
	}

	/** Runs vanilla's spawn enchanting on {@link #ROLLS} zombies with an iron sword and helmet: [swords enchanted, helmets enchanted, swords with key]. */
	private static int[] spawnGear(MinecraftServer server, DifficultyInstance difficulty, ResourceKey<Enchantment> key) {
		int[] counts = new int[3];
		for (int i = 0; i < ROLLS; i++) {
			Zombie zombie = equippedZombie(server, difficulty);
			ItemStack sword = zombie.getItemBySlot(EquipmentSlot.MAINHAND);
			counts[0] += sword.isEnchanted() ? 1 : 0;
			counts[1] += zombie.getItemBySlot(EquipmentSlot.HEAD).isEnchanted() ? 1 : 0;
			counts[2] += has(sword, key) ? 1 : 0;
		}
		return counts;
	}

	private static int maxSwordLevel(MinecraftServer server, DifficultyInstance difficulty) {
		int max = 0;
		for (int i = 0; i < ROLLS; i++) {
			ItemEnchantments enchantments = equippedZombie(server, difficulty).getItemBySlot(EquipmentSlot.MAINHAND).getEnchantments();
			for (var entry : enchantments.entrySet()) {
				max = Math.max(max, entry.getIntValue());
			}
		}
		return max;
	}

	private static Zombie equippedZombie(MinecraftServer server, DifficultyInstance difficulty) {
		ServerLevel level = server.overworld();
		Zombie zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
		zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		try {
			Method method = Mob.class.getDeclaredMethod("populateDefaultEquipmentEnchantments", ServerLevelAccessor.class, RandomSource.class, DifficultyInstance.class);
			method.setAccessible(true);
			method.invoke(zombie, level, level.getRandom(), difficulty);
		} catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException e) {
			throw new IllegalStateException(e);
		}
		return zombie;
	}

	private static boolean providerGives(MinecraftServer server, Item item, ResourceKey<EnchantmentProvider> provider, ResourceKey<Enchantment> key) {
		ServerLevel level = server.overworld();
		ItemStack stack = new ItemStack(item);
		EnchantmentHelper.enchantItemFromProvider(stack, level.registryAccess(), provider, new DifficultyInstance(Difficulty.HARD, 0, 0, 0.0F), level.getRandom());
		return has(stack, key);
	}

	private static boolean has(ItemStack stack, ResourceKey<Enchantment> key) {
		return level(stack, key) > 0;
	}

	private static int level(ItemStack stack, ResourceKey<Enchantment> key) {
		ItemEnchantments enchantments = EnchantmentHelper.getEnchantmentsForCrafting(stack);
		for (Holder<Enchantment> holder : enchantments.keySet()) {
			if (holder.is(key)) {
				return enchantments.getLevel(holder);
			}
		}
		return 0;
	}

	private static double average(List<MerchantOffer> offers) {
		return offers.stream().mapToInt(o -> o.getBaseCostA().getCount()).average().orElse(0);
	}
}
