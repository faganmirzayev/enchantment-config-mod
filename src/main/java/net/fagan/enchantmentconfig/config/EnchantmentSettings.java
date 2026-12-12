package net.fagan.enchantmentconfig.config;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

/**
 * Overrides for one enchantment as stored in the config file.
 *
 * <p>A {@code null} max level or weight means "keep whatever the data pack defines"; empty add/remove
 * lists mean "no change". An all-default instance therefore reproduces vanilla behavior exactly.
 */
public record EnchantmentSettings(
		boolean enabled,
		@Nullable Integer maxLevel,
		@Nullable Integer weight,
		List<Identifier> supportedItemsAdd,
		List<Identifier> supportedItemsRemove,
		List<Identifier> conflictsAdd,
		List<Identifier> conflictsRemove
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
		return new EnchantmentSettings(true, maxLevel, weight, List.of(), List.of(), List.of(), List.of());
	}

	public EnchantmentSettings withEnabled(boolean value) {
		return new EnchantmentSettings(value, maxLevel, weight, supportedItemsAdd, supportedItemsRemove, conflictsAdd, conflictsRemove);
	}

	public EnchantmentSettings withMaxLevel(int value) {
		return new EnchantmentSettings(enabled, value, weight, supportedItemsAdd, supportedItemsRemove, conflictsAdd, conflictsRemove);
	}

	public EnchantmentSettings withWeight(int value) {
		return new EnchantmentSettings(enabled, maxLevel, value, supportedItemsAdd, supportedItemsRemove, conflictsAdd, conflictsRemove);
	}

	/** Moves {@code item} into the add list (or remove list), taking it out of the opposite list. */
	public EnchantmentSettings withSupportedItem(Identifier item, boolean add) {
		List<Identifier> adds = toggled(supportedItemsAdd, item, add);
		List<Identifier> removes = toggled(supportedItemsRemove, item, !add);
		return new EnchantmentSettings(enabled, maxLevel, weight, adds, removes, conflictsAdd, conflictsRemove);
	}

	/** Moves {@code other} into the conflict add list (or remove list), taking it out of the opposite list. */
	public EnchantmentSettings withConflict(Identifier other, boolean add) {
		List<Identifier> adds = toggled(conflictsAdd, other, add);
		List<Identifier> removes = toggled(conflictsRemove, other, !add);
		return new EnchantmentSettings(enabled, maxLevel, weight, supportedItemsAdd, supportedItemsRemove, adds, removes);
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
