package net.fagan.enchantmentconfig.network;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

import net.fagan.enchantmentconfig.EnchantmentConfig;
import net.fagan.enchantmentconfig.apply.DataPackDefaults;
import net.fagan.enchantmentconfig.config.AnvilSettings;
import net.fagan.enchantmentconfig.config.ConfigData;
import net.fagan.enchantmentconfig.config.EnchantabilitySettings;
import net.fagan.enchantmentconfig.config.EnchantingTableSettings;
import net.fagan.enchantmentconfig.config.EnchantmentSettings;
import net.fagan.enchantmentconfig.config.EnchantmentSources;
import net.fagan.enchantmentconfig.config.ExistingItemPolicy;
import net.fagan.enchantmentconfig.config.GrindstoneSettings;
import net.fagan.enchantmentconfig.config.LootCategory;
import net.fagan.enchantmentconfig.config.LootSettings;
import net.fagan.enchantmentconfig.config.MobEquipmentSettings;
import net.fagan.enchantmentconfig.config.TradeSettings;
import net.fagan.enchantmentconfig.preset.ConfigFolder;

/**
 * Server-to-client copy of the server's full config. There is deliberately no client-to-server
 * counterpart: config changes only ever come from the server's file and its op-only commands.
 *
 * <p>The first field is a protocol version. A client that does not understand the version skips
 * the rest and reports {@link #config()} as null instead of failing to decode, which would
 * disconnect it. Bump {@link #PROTOCOL} whenever the wire layout changes.
 *
 * <p>The body is gzip-compressed: configs are mostly repeated IDs, so this shrinks large ones about
 * tenfold. A config whose compressed body is still over {@link #MAX_SIZE} is replaced by a
 * {@linkplain #tooLarge() "too large" notice}, so clients drop their old copy instead of keeping it.
 *
 * <p>{@code defaults} carries each enchantment's data pack max level and weight. The client cannot
 * read them from its own registry, because the server sends it the already-modified definitions,
 * and the config screen needs them to show and reset to the defaults.
 */
public record ConfigSyncPayload(int protocol, @Nullable ConfigData config, Map<Identifier, DataPackValues> defaults, List<String> presets)
		implements CustomPacketPayload {
	/**
	 * 2: added the anvil and grindstone sections. 3: added enchanting_table, existing_items and
	 * enchantability. 4: added villager_trades, loot, mob_equipment and per-enchantment
	 * trade_max_level and sources. 5: added the data pack defaults. 6: added the user preset names.
	 * 7: gzip-compressed body, and the "too large" notice.
	 */
	public static final int PROTOCOL = 7;
	/** Bounds the preset list of a packet; far more than anyone keeps in a folder. */
	public static final int MAX_PRESETS = 1024;
	public static final Type<ConfigSyncPayload> TYPE = new Type<>(EnchantmentConfig.id("config_sync"));
	/** Upper bound for the split (large) payload; a vanilla-sized config is a few kilobytes. */
	public static final int MAX_SIZE = 8 * 1024 * 1024;
	/** Bounds decompression on the client, so a crafted packet cannot exhaust memory. */
	public static final int MAX_BODY_SIZE = 64 * 1024 * 1024;
	public static final StreamCodec<FriendlyByteBuf, ConfigSyncPayload> CODEC = StreamCodec.of(ConfigSyncPayload::write, ConfigSyncPayload::read);

	/** An enchantment's max level and weight as its data pack defined them, before this mod's changes. */
	public record DataPackValues(int maxLevel, int weight) { }

	public ConfigSyncPayload {
		defaults = Map.copyOf(defaults);
		presets = List.copyOf(presets);
	}

	/** The current snapshot plus the data pack defaults recorded by the last registry load and the server's user presets. */
	public static ConfigSyncPayload of(ConfigData config) {
		Map<Identifier, DataPackValues> defaults = new LinkedHashMap<>();
		DataPackDefaults.all().forEach((id, s) -> defaults.put(id,
				new DataPackValues(Objects.requireNonNull(s.maxLevel()), Objects.requireNonNull(s.weight()))));
		List<String> presets = ConfigFolder.PRESETS.names();
		return new ConfigSyncPayload(PROTOCOL, config, defaults, presets.subList(0, Math.min(presets.size(), MAX_PRESETS)));
	}

	/** Tells clients the server's config is too large to send; they fall back to vanilla predictions. */
	public static ConfigSyncPayload tooLarge() {
		return new ConfigSyncPayload(PROTOCOL, null, Map.of(), List.of());
	}

	/** Whether this is the {@link #tooLarge()} notice (rather than a config or an unknown protocol). */
	public boolean isTooLarge() {
		return protocol == PROTOCOL && config == null;
	}

	@Override
	public Type<ConfigSyncPayload> type() {
		return TYPE;
	}

	private static void write(FriendlyByteBuf buf, ConfigSyncPayload payload) {
		buf.writeVarInt(PROTOCOL);
		byte[] body = payload.config == null ? null : compressedBody(payload);
		buf.writeBoolean(body != null);
		if (body != null) {
			buf.writeByteArray(body);
		} // Otherwise the "too large" notice: no config, or one whose body a client would refuse to unpack.
	}

	/**
	 * The gzip-compressed body of a config payload, or null when the uncompressed body is over the
	 * limit clients accept, in which case only the "too large" notice can be sent.
	 */
	public static byte @Nullable [] compressedBody(ConfigSyncPayload payload) {
		FriendlyByteBuf body = new FriendlyByteBuf(Unpooled.buffer());
		try {
			writeBody(body, payload);
			if (body.readableBytes() > MAX_BODY_SIZE) {
				return null;
			}
			ByteArrayOutputStream compressed = new ByteArrayOutputStream();
			try (GZIPOutputStream gzip = new GZIPOutputStream(compressed)) {
				body.readBytes(gzip, body.readableBytes());
			} catch (IOException e) {
				throw new UncheckedIOException(e); // In-memory streams do not fail.
			}
			return compressed.toByteArray();
		} finally {
			body.release();
		}
	}

	private static void writeBody(FriendlyByteBuf buf, ConfigSyncPayload payload) {
		ConfigData config = Objects.requireNonNull(payload.config);
		buf.writeBoolean(config.noConflicts());
		writeAnvil(buf, config.anvil());
		writeGrindstone(buf, config.grindstone());
		writeEnchantingTable(buf, config.enchantingTable());
		buf.writeVarInt(config.existingItems().ordinal());
		writeIdValues(buf, config.enchantability().materials());
		writeIdValues(buf, config.enchantability().items());
		writeTrades(buf, config.villagerTrades());
		writeLoot(buf, config.loot());
		writeMobEquipment(buf, config.mobEquipment());
		buf.writeVarInt(config.enchantments().size());
		config.enchantments().forEach((id, s) -> {
			buf.writeIdentifier(id);
			buf.writeBoolean(s.enabled());
			buf.writeNullable(s.maxLevel(), FriendlyByteBuf::writeVarInt);
			buf.writeNullable(s.weight(), FriendlyByteBuf::writeVarInt);
			writeIds(buf, s.supportedItemsAdd());
			writeIds(buf, s.supportedItemsRemove());
			writeIds(buf, s.conflictsAdd());
			writeIds(buf, s.conflictsRemove());
			buf.writeNullable(s.tradeMaxLevel(), FriendlyByteBuf::writeVarInt);
			buf.writeBoolean(s.sources().villagerTrades());
			buf.writeBoolean(s.sources().loot());
			buf.writeBoolean(s.sources().mobEquipment());
		});
		buf.writeVarInt(payload.defaults.size());
		payload.defaults.forEach((id, values) -> {
			buf.writeIdentifier(id);
			buf.writeVarInt(values.maxLevel());
			buf.writeVarInt(values.weight());
		});
		buf.writeVarInt(payload.presets.size());
		payload.presets.forEach(name -> buf.writeUtf(name, ConfigFolder.MAX_NAME_LENGTH));
	}

	private static ConfigSyncPayload read(FriendlyByteBuf buf) {
		int protocol = buf.readVarInt();
		if (protocol != PROTOCOL) {
			buf.skipBytes(buf.readableBytes());
			return new ConfigSyncPayload(protocol, null, Map.of(), List.of());
		}
		if (!buf.readBoolean()) {
			return tooLarge();
		}

		byte[] raw;
		try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(buf.readByteArray(MAX_SIZE)))) {
			raw = in.readNBytes(MAX_BODY_SIZE + 1);
		} catch (IOException e) {
			throw new DecoderException("Enchantment Config sync: damaged body", e);
		}
		if (raw.length > MAX_BODY_SIZE) {
			throw new DecoderException("Enchantment Config sync: body expands past " + MAX_BODY_SIZE + " bytes");
		}
		return readBody(protocol, new FriendlyByteBuf(Unpooled.wrappedBuffer(raw)));
	}

	private static ConfigSyncPayload readBody(int protocol, FriendlyByteBuf buf) {
		boolean noConflicts = buf.readBoolean();
		AnvilSettings anvil = readAnvil(buf);
		GrindstoneSettings grindstone = readGrindstone(buf);
		EnchantingTableSettings enchantingTable = readEnchantingTable(buf);
		ExistingItemPolicy existingItems = readPolicy(buf);
		EnchantabilitySettings enchantability = new EnchantabilitySettings(readIdValues(buf), readIdValues(buf));
		TradeSettings trades = readTrades(buf);
		LootSettings loot = readLoot(buf);
		MobEquipmentSettings mobEquipment = readMobEquipment(buf);
		int count = readCount(buf, ConfigData.MAX_ENCHANTMENTS);
		Map<Identifier, EnchantmentSettings> enchantments = new LinkedHashMap<>();
		for (int i = 0; i < count; i++) {
			Identifier id = buf.readIdentifier();
			boolean enabled = buf.readBoolean();
			Integer maxLevel = clamp(buf.readNullable(FriendlyByteBuf::readVarInt), EnchantmentSettings.MIN_LEVEL, EnchantmentSettings.MAX_LEVEL);
			Integer weight = clamp(buf.readNullable(FriendlyByteBuf::readVarInt), EnchantmentSettings.MIN_WEIGHT, EnchantmentSettings.MAX_WEIGHT);
			List<Identifier> itemsAdd = readIds(buf);
			List<Identifier> itemsRemove = readIds(buf);
			List<Identifier> conflictsAdd = readIds(buf);
			List<Identifier> conflictsRemove = readIds(buf);
			Integer tradeMaxLevel = clamp(buf.readNullable(FriendlyByteBuf::readVarInt), EnchantmentSettings.MIN_LEVEL, EnchantmentSettings.MAX_LEVEL);
			EnchantmentSources sources = new EnchantmentSources(buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
			enchantments.put(id, new EnchantmentSettings(enabled, maxLevel, weight, itemsAdd, itemsRemove, conflictsAdd, conflictsRemove, tradeMaxLevel, sources));
		}

		int defaultCount = readCount(buf, ConfigData.MAX_ENCHANTMENTS);
		Map<Identifier, DataPackValues> defaults = new LinkedHashMap<>();
		for (int i = 0; i < defaultCount; i++) {
			defaults.put(buf.readIdentifier(), new DataPackValues(
					Math.clamp(buf.readVarInt(), EnchantmentSettings.MIN_LEVEL, EnchantmentSettings.MAX_LEVEL),
					Math.clamp(buf.readVarInt(), EnchantmentSettings.MIN_WEIGHT, EnchantmentSettings.MAX_WEIGHT)));
		}

		int presetCount = readCount(buf, MAX_PRESETS);
		List<String> presets = new ArrayList<>(presetCount);
		for (int i = 0; i < presetCount; i++) {
			presets.add(buf.readUtf(ConfigFolder.MAX_NAME_LENGTH));
		}

		return new ConfigSyncPayload(protocol, new ConfigData(noConflicts, anvil, grindstone, enchantingTable, existingItems, enchantability,
				trades, loot, mobEquipment, enchantments), defaults, presets);
	}

	private static void writeAnvil(FriendlyByteBuf buf, AnvilSettings anvil) {
		buf.writeBoolean(anvil.tooExpensiveEnabled());
		buf.writeVarInt(anvil.tooExpensiveCap());
		buf.writeDouble(anvil.priorWorkPenaltyMultiplier());
		buf.writeDouble(anvil.bookCostMultiplier());
		buf.writeDouble(anvil.itemCostMultiplier());
		buf.writeBoolean(anvil.sameLevelUpgrade());
	}

	/** Clamps like the file loader does, so a bad packet cannot produce an invalid record. */
	private static AnvilSettings readAnvil(FriendlyByteBuf buf) {
		return new AnvilSettings(
				buf.readBoolean(),
				Math.clamp(buf.readVarInt(), AnvilSettings.MIN_CAP, AnvilSettings.MAX_CAP),
				readMultiplier(buf),
				readMultiplier(buf),
				readMultiplier(buf),
				buf.readBoolean());
	}

	private static void writeGrindstone(FriendlyByteBuf buf, GrindstoneSettings grindstone) {
		buf.writeDouble(grindstone.xpRefundMultiplier());
		buf.writeBoolean(grindstone.transferToBook());
	}

	private static GrindstoneSettings readGrindstone(FriendlyByteBuf buf) {
		return new GrindstoneSettings(readMultiplier(buf), buf.readBoolean());
	}

	private static void writeEnchantingTable(FriendlyByteBuf buf, EnchantingTableSettings table) {
		for (int slot = 0; slot < EnchantingTableSettings.SLOTS; slot++) {
			buf.writeVarInt(table.lapisCost(slot));
			buf.writeVarInt(table.levelCost(slot));
		}
		buf.writeDouble(table.bookshelfMultiplier());
		buf.writeVarInt(table.bookshelfCap());
		buf.writeVarInt(table.minEnchantments());
		buf.writeVarInt(table.maxEnchantments());
		buf.writeBoolean(table.showAllEnchantments());
	}

	private static EnchantingTableSettings readEnchantingTable(FriendlyByteBuf buf) {
		List<Integer> lapis = new ArrayList<>();
		List<Integer> levels = new ArrayList<>();
		for (int slot = 0; slot < EnchantingTableSettings.SLOTS; slot++) {
			lapis.add(Math.clamp(buf.readVarInt(), EnchantingTableSettings.MIN_LAPIS, EnchantingTableSettings.MAX_LAPIS));
			levels.add(Math.clamp(buf.readVarInt(), EnchantingTableSettings.MIN_LEVELS, EnchantingTableSettings.MAX_LEVELS));
		}
		return new EnchantingTableSettings(lapis, levels,
				readMultiplier(buf),
				Math.clamp(buf.readVarInt(), 0, EnchantingTableSettings.MAX_BOOKSHELF_CAP),
				Math.clamp(buf.readVarInt(), EnchantingTableSettings.MIN_ENCHANTMENTS, EnchantingTableSettings.MAX_ENCHANTMENTS),
				Math.clamp(buf.readVarInt(), 0, EnchantingTableSettings.MAX_ENCHANTMENTS),
				buf.readBoolean());
	}

	private static void writeTrades(FriendlyByteBuf buf, TradeSettings trades) {
		buf.writeDouble(trades.bookPriceMultiplier());
		buf.writeVarInt(trades.bookMinPrice());
		buf.writeVarInt(trades.bookMaxPrice());
	}

	private static TradeSettings readTrades(FriendlyByteBuf buf) {
		double multiplier = readMultiplier(buf);
		int min = Math.clamp(buf.readVarInt(), TradeSettings.MIN_PRICE, TradeSettings.MAX_PRICE);
		int max = Math.clamp(buf.readVarInt(), min, TradeSettings.MAX_PRICE);
		return new TradeSettings(multiplier, min, max);
	}

	private static void writeLoot(FriendlyByteBuf buf, LootSettings loot) {
		for (LootCategory category : LootCategory.values()) {
			buf.writeDouble(loot.get(category).enchantChance());
			buf.writeDouble(loot.get(category).levelMultiplier());
		}
	}

	private static LootSettings readLoot(FriendlyByteBuf buf) {
		Map<LootCategory, LootSettings.Category> categories = new EnumMap<>(LootCategory.class);
		for (LootCategory category : LootCategory.values()) {
			categories.put(category, new LootSettings.Category(readChance(buf), readMultiplier(buf)));
		}
		return new LootSettings(categories);
	}

	private static void writeMobEquipment(FriendlyByteBuf buf, MobEquipmentSettings mobs) {
		buf.writeDouble(mobs.weaponChance());
		buf.writeDouble(mobs.armorChance());
		buf.writeBoolean(mobs.scaleWithDifficulty());
		buf.writeVarInt(mobs.minPower());
		buf.writeVarInt(mobs.maxPower());
	}

	private static MobEquipmentSettings readMobEquipment(FriendlyByteBuf buf) {
		double weapon = readChance(buf);
		double armor = readChance(buf);
		boolean scale = buf.readBoolean();
		int min = Math.clamp(buf.readVarInt(), MobEquipmentSettings.MIN_POWER, MobEquipmentSettings.MAX_POWER);
		int max = Math.clamp(buf.readVarInt(), min, MobEquipmentSettings.MAX_POWER);
		return new MobEquipmentSettings(weapon, armor, scale, min, max);
	}

	private static double readChance(FriendlyByteBuf buf) {
		double value = buf.readDouble();
		return Double.isNaN(value) ? 1.0 : Math.clamp(value, 0.0, 1.0);
	}

	private static ExistingItemPolicy readPolicy(FriendlyByteBuf buf) {
		int ordinal = buf.readVarInt();
		ExistingItemPolicy[] values = ExistingItemPolicy.values();
		return ordinal >= 0 && ordinal < values.length ? values[ordinal] : ExistingItemPolicy.VANILLA;
	}

	private static void writeIdValues(FriendlyByteBuf buf, Map<Identifier, Integer> map) {
		buf.writeVarInt(map.size());
		map.forEach((id, value) -> {
			buf.writeIdentifier(id);
			buf.writeVarInt(value);
		});
	}

	private static Map<Identifier, Integer> readIdValues(FriendlyByteBuf buf) {
		int size = readCount(buf, EnchantabilitySettings.MAX_ENTRIES);
		Map<Identifier, Integer> map = new LinkedHashMap<>();
		for (int i = 0; i < size; i++) {
			map.put(buf.readIdentifier(), Math.clamp(buf.readVarInt(), EnchantabilitySettings.MIN_VALUE, EnchantabilitySettings.MAX_VALUE));
		}
		return map;
	}

	private static double readMultiplier(FriendlyByteBuf buf) {
		double value = buf.readDouble();
		return Double.isNaN(value) ? 1.0 : Math.clamp(value, AnvilSettings.MIN_MULTIPLIER, AnvilSettings.MAX_MULTIPLIER);
	}

	private static void writeIds(FriendlyByteBuf buf, List<Identifier> ids) {
		buf.writeVarInt(ids.size());
		ids.forEach(buf::writeIdentifier);
	}

	private static List<Identifier> readIds(FriendlyByteBuf buf) {
		int size = readCount(buf, EnchantmentSettings.MAX_LIST_SIZE);
		List<Identifier> ids = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			ids.add(buf.readIdentifier());
		}
		return ids;
	}

	/** Reads a collection size and rejects values a valid {@link ConfigData} can never have. */
	private static int readCount(FriendlyByteBuf buf, int max) {
		int count = buf.readVarInt();
		if (count < 0 || count > max) {
			throw new DecoderException("Enchantment Config sync: count " + count + " is outside 0.." + max);
		}
		return count;
	}

	private static @Nullable Integer clamp(@Nullable Integer value, int min, int max) {
		return value == null ? null : Math.max(min, Math.min(max, value));
	}
}
