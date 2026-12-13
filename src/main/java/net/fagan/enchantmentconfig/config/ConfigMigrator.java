package net.fagan.enchantmentconfig.config;

import java.util.List;
import java.util.function.UnaryOperator;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * Upgrades the raw JSON of older config files to the current format before it is parsed.
 *
 * <p>To change the format: bump {@link #CURRENT_VERSION} and append one step to {@link #STEPS} that
 * turns version {@code n} into {@code n + 1}. Steps work on JSON rather than on {@link ConfigData},
 * so they can still read fields the current model no longer has.
 */
final class ConfigMigrator {
	static final String VERSION_FIELD = "config_version";
	static final int CURRENT_VERSION = 4;

	/** {@code STEPS.get(n)} migrates version {@code n} to {@code n + 1}. */
	private static final List<UnaryOperator<JsonObject>> STEPS = List.of(
			// 0 -> 1: phase-1 files had no version field; the format is otherwise unchanged.
			root -> root,
			// 1 -> 2: added the optional "anvil" and "grindstone" sections; absent means vanilla, so
			// nothing to rewrite. The migrated file is saved with both sections filled in.
			root -> root,
			// 2 -> 3: added the optional "enchanting_table", "existing_items" and "enchantability"
			// sections; absent means vanilla, so again nothing to rewrite.
			root -> root,
			// 3 -> 4: added the optional "villager_trades", "loot" and "mob_equipment" sections and the
			// per-enchantment "trade_max_level" and "sources"; absent means vanilla.
			root -> root);

	static {
		if (STEPS.size() != CURRENT_VERSION) {
			throw new IllegalStateException("ConfigMigrator needs exactly one step per version");
		}
	}

	/** The result of migrating; {@code fromVersion} is the version the file was written with. */
	record Migrated(JsonObject root, int fromVersion) { }

	private ConfigMigrator() { }

	/**
	 * Returns the version the file declares: 0 if the field is absent (phase-1 files), or -1 if the
	 * field is present but not a non-negative whole number.
	 */
	static int versionOf(JsonObject root) {
		JsonElement element = root.get(VERSION_FIELD);
		if (element == null) {
			return 0;
		}

		if (element instanceof JsonPrimitive p && p.isNumber() && p.getAsDouble() == Math.rint(p.getAsDouble()) && p.getAsDouble() >= 0) {
			return (int) Math.min(Integer.MAX_VALUE, p.getAsDouble());
		}

		return -1;
	}

	/** Runs every step from the file's version up to the current one. Newer files are returned unchanged. */
	static Migrated migrate(JsonObject root, int fromVersion) {
		JsonObject migrated = root.deepCopy();
		for (int version = fromVersion; version < CURRENT_VERSION; version++) {
			migrated = STEPS.get(version).apply(migrated);
		}

		return new Migrated(migrated, fromVersion);
	}
}
