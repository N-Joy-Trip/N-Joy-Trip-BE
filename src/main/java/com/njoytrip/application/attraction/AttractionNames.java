package com.njoytrip.application.attraction;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

public final class AttractionNames {

	private AttractionNames() {}

	public static String normalizedName(String name) {
		return Normalizer.normalize(name, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
	}

	public static <T> List<T> match(List<T> candidates, Function<T, String> label, String reference) {
		String name = normalizedName(reference);
		var exact = candidates.stream().filter(visit -> normalizedName(label.apply(visit)).equals(name)).toList();
		if (!exact.isEmpty() || name.length() < 2) {
			return exact;
		}
		var partial = candidates.stream().filter(visit -> normalizedName(label.apply(visit)).contains(name)).toList();
		var trailing = partial.stream().filter(item -> {
			String[] words = label.apply(item).strip().split("\\s+", 2);
			return words.length == 2 && normalizedName(words[1]).equals(name);
		}).toList();
		if (!trailing.isEmpty()) {
			return trailing;
		}
		if (!partial.isEmpty() || name.length() < 4) {
			return partial;
		}
		return candidates.stream().filter(visit -> oneEditApart(name, normalizedName(label.apply(visit)))
			|| Arrays.stream(label.apply(visit).split("\\s+"))
				.map(AttractionNames::normalizedName).anyMatch(word -> oneEditApart(name, word))).toList();
	}

	private static boolean oneEditApart(String first, String second) {
		if (first.length() > second.length()) {
			return oneEditApart(second, first);
		}
		int difference = second.length() - first.length();
		if (difference > 1) {
			return false;
		}
		int prefix = 0;
		while (prefix < first.length() && first.charAt(prefix) == second.charAt(prefix)) {
			prefix++;
		}
		int skip = difference == 0 ? 1 : 0;
		return prefix == first.length() || first.regionMatches(prefix + skip, second, prefix + 1, first.length() - prefix - skip);
	}
}
