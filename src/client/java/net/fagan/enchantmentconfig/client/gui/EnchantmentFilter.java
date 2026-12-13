package net.fagan.enchantmentconfig.client.gui;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * The list screen's search and filters. An empty {@code mod} or {@code itemType} means "any".
 * Every word of the query must appear in the name, id or mod name, so "fire asp" finds Fire Aspect.
 */
public record EnchantmentFilter(String query, String mod, String itemType) implements Predicate<EnchantmentInfo> {
	public static final String ANY = "";
	public static final EnchantmentFilter NONE = new EnchantmentFilter("", ANY, ANY);

	@Override
	public boolean test(EnchantmentInfo info) {
		if (!mod.isEmpty() && !mod.equals(info.modName())) {
			return false;
		}
		if (!itemType.isEmpty() && !info.itemTypes().contains(itemType)) {
			return false;
		}
		String text = info.searchText();
		for (String word : query.toLowerCase(Locale.ROOT).trim().split("\\s+")) {
			if (!word.isEmpty() && !text.contains(word)) {
				return false;
			}
		}
		return true;
	}

	public EnchantmentFilter withQuery(String value) {
		return new EnchantmentFilter(value, mod, itemType);
	}

	public EnchantmentFilter withMod(String value) {
		return new EnchantmentFilter(query, value, itemType);
	}

	public EnchantmentFilter withItemType(String value) {
		return new EnchantmentFilter(query, mod, value);
	}

	/** {@link #ANY} followed by the distinct values present, sorted: the choices of a filter button. */
	public static List<String> choices(List<EnchantmentInfo> infos, Function<EnchantmentInfo, String> field) {
		return Stream.concat(Stream.of(ANY),
				infos.stream().map(field).distinct().sorted(String.CASE_INSENSITIVE_ORDER)).toList();
	}
}
