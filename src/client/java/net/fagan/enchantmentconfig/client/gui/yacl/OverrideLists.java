package net.fagan.enchantmentconfig.client.gui.yacl;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import net.minecraft.resources.Identifier;

import net.fagan.enchantmentconfig.EnchantmentConfig;

/**
 * Edits an add/remove override pair (conflicts or supported items) as the player sees it: "added"
 * holds entries the data pack does not have, "removed" holds data pack entries taken away.
 *
 * <p>The commands can only move an id into the add or the remove list, never back to "no override".
 * So instead of mirroring the lists, this compares what is in effect before and after the edit and
 * sends add or remove only for ids whose effect changes. Redundant overrides (adding something the
 * data pack already has) are hidden, since they change nothing.
 *
 * @param inDataPack whether the data pack definition already includes the id
 */
record OverrideLists(List<Identifier> add, List<Identifier> remove, Predicate<Identifier> inDataPack) {
	/** Overrides that change something: the "added" list shown to the player. */
	List<String> shownAdded() {
		return add.stream().filter(inDataPack.negate()).map(Identifier::toString).toList();
	}

	/** The "removed" list shown to the player. */
	List<String> shownRemoved() {
		return remove.stream().filter(inDataPack).map(Identifier::toString).toList();
	}

	/**
	 * Sends the commands that turn the current effect into the edited one.
	 *
	 * @param send receives each id and whether it must end up in effect (add) or not (remove)
	 */
	void apply(List<String> editedAdded, List<String> editedRemoved, BiConsumer<Identifier, Boolean> send) {
		List<Identifier> newAdded = parse(editedAdded);
		List<Identifier> newRemoved = parse(editedRemoved);
		Set<Identifier> touched = new LinkedHashSet<>();
		touched.addAll(add);
		touched.addAll(remove);
		touched.addAll(newAdded);
		touched.addAll(newRemoved);
		for (Identifier id : touched) {
			boolean now = add.contains(id) || (inDataPack.test(id) && !remove.contains(id));
			boolean wanted = newAdded.contains(id) || (inDataPack.test(id) && !newRemoved.contains(id));
			if (now != wanted) {
				send.accept(id, wanted);
			}
		}
	}

	/** Ids typed by the player; ones that do not parse are skipped. Unknown ids are rejected by the server. */
	private static List<Identifier> parse(List<String> values) {
		return values.stream()
				.map(String::trim)
				.filter(value -> !value.isEmpty())
				.map(value -> {
					Identifier id = Identifier.tryParse(value);
					if (id == null) {
						EnchantmentConfig.LOGGER.warn("Ignoring '{}': not a valid id", value);
					}
					return id;
				})
				.filter(Objects::nonNull)
				.distinct()
				.toList();
	}
}
