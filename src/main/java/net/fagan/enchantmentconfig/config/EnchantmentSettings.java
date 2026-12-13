package net.fagan.enchantmentconfig.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

/**
 * Overrides for one enchantment as stored in the config file.
 *
 * <p>A {@code null} max level or weight means "keep whatever the data pack defines"; empty add/remove
 * lists mean "no change". A {@code null} trade max level means "the enchantment's max level", and
 * {@link EnchantmentSources#ALL} lets every random source hand it out. An all-default instance
 * therefore reproduces vanilla behavior exactly.
 */
public record EnchantmentSettings(
		boolean enabled,
		@Nullable Integer maxLevel,
		@Nullable Integer weight,
		List<Identifier> supportedItemsAdd,
		List<Identifier> supportedItemsRemove,
		List<Identifier> conflictsAdd,
		List<Identifier> conflictsRemove,
		@Nullable Integer tradeMaxLevel,
		EnchantmentSources sources
) {
	/** Bounds enforced by the vanilla enchantment codec. */
	public static final int MIN_LEVEL = 1;
	public static final int MAX_LEVEL = 255;
	public static final int MIN_WEIGHT = 1;
	public static final int MAX_WEIGHT = 1024;
	/** Upper bound on each add/remove list, so a hostile or broken file or packet cannot grow without limit. */
	public static final int MAX_LIST_SIZE = 1024;

	/**
	 * Every instance is valid: whatever builds one (file loader, command, network decoder) must clamp
	 * or drop bad input first. Violations here are bugs and fail loudly.
	 */
	public EnchantmentSettings {
		checkRange("max_level", maxLevel, MIN_LEVEL, MAX_LEVEL);
		checkRange("weight", weight, MIN_WEIGHT, MAX_WEIGHT);
		checkRange("trade_max_level", tradeMaxLevel, MIN_LEVEL, MAX_LEVEL);
		Objects.requireNonNull(sources, "sources");
		checkSize("supported_items.add", supportedItemsAdd);
		checkSize("supported_items.remove", supportedItemsRemove);
		checkSize("conflicts.add", conflictsAdd);
		checkSize("conflicts.remove", conflictsRemove);
		supportedItemsAdd = List.copyOf(supportedItemsAdd);
		supportedItemsRemove = List.copyOf(supportedItemsRemove);
		conflictsAdd = List.copyOf(conflictsAdd);
		conflictsRemove = List.copyOf(conflictsRemove);
	}

	public static EnchantmentSettings of(@Nullable Integer maxLevel, @Nullable Integer weight) {
		return new EnchantmentSettings(true, maxLevel, weight, List.of(), List.of(), List.of(), List.of(), null, EnchantmentSources.ALL);
	}

	public EnchantmentSettings withEnabled(boolean value) {
		return new EnchantmentSettings(value, maxLevel, weight, supportedItemsAdd, supportedItemsRemove, conflictsAdd, conflictsRemove, tradeMaxLevel, sources);
	}

	public EnchantmentSettings withMaxLevel(int value) {
		return new EnchantmentSettings(enabled, value, weight, supportedItemsAdd, supportedItemsRemove, conflictsAdd, conflictsRemove, tradeMaxLevel, sources);
	}

	public EnchantmentSettings withWeight(int value) {
		return new EnchantmentSettings(enabled, maxLevel, value, supportedItemsAdd, supportedItemsRemove, conflictsAdd, conflictsRemove, tradeMaxLevel, sources);
	}

	public EnchantmentSettings withTradeMaxLevel(@Nullable Integer value) {
		return new EnchantmentSettings(enabled, maxLevel, weight, supportedItemsAdd, supportedItemsRemove, conflictsAdd, conflictsRemove, value, sources);
	}

	public EnchantmentSettings withSource(AcquisitionSource source, boolean value) {
		return new EnchantmentSettings(enabled, maxLevel, weight, supportedItemsAdd, supportedItemsRemove, conflictsAdd, conflictsRemove, tradeMaxLevel, sources.with(source, value));
	}

	/** Moves {@code item} into the add list (or remove list), taking it out of the opposite list. */
	public EnchantmentSettings withSupportedItem(Identifier item, boolean add) {
		List<Identifier> adds = toggled(supportedItemsAdd, item, add);
		List<Identifier> removes = toggled(supportedItemsRemove, item, !add);
		return new EnchantmentSettings(enabled, maxLevel, weight, adds, removes, conflictsAdd, conflictsRemove, tradeMaxLevel, sources);
	}

	/** Moves {@code other} into the conflict add list (or remove list), taking it out of the opposite list. */
	public EnchantmentSettings withConflict(Identifier other, boolean add) {
		List<Identifier> adds = toggled(conflictsAdd, other, add);
		List<Identifier> removes = toggled(conflictsRemove, other, !add);
		return new EnchantmentSettings(enabled, maxLevel, weight, supportedItemsAdd, supportedItemsRemove, adds, removes, tradeMaxLevel, sources);
	}

	public boolean changesDefinition() {
		return maxLevel != null || weight != null;
	}

	private static void checkRange(String name, @Nullable Integer value, int min, int max) {
		if (value != null && (value < min || value > max)) {
			throw new IllegalArgumentException(name + " " + value + " is outside " + min + ".." + max);
		}
	}

	private static void checkSize(String name, List<Identifier> list) {
		if (list.size() > MAX_LIST_SIZE) {
			throw new IllegalArgumentException(name + " has " + list.size() + " entries; the limit is " + MAX_LIST_SIZE);
		}
	}

	private static List<Identifier> toggled(List<Identifier> list, Identifier id, boolean present) {
		List<Identifier> copy = new ArrayList<>(list);
		copy.remove(id);
		if (present) {
			copy.add(id);
		}
		return copy;
	}
}
