package com.njoytrip.application.attraction;

import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class AttractionRegion {

	private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");
	private static final List<String> SUFFIXES =
		List.of("특별자치도", "특별자치시", "특별시", "광역시", "도", "시", "군", "구", "읍", "면", "동");

	private AttractionRegion() {
	}

	public static List<List<String>> searchTerms(String region) {
		if (region == null) {
			return List.of();
		}
		return WORD.matcher(region).results().map(MatchResult::group).distinct().map(AttractionRegion::variants).toList();
	}

	public static boolean matches(String address, List<List<String>> regionTerms) {
		if (regionTerms.isEmpty()) {
			return true;
		}
		var words = WORD.matcher(address).results().map(MatchResult::group).toList();
		return regionTerms.stream().allMatch(terms -> terms.stream().anyMatch(words::contains));
	}

	public static String semanticQuery(String query, String region) {
		String names = searchTerms(region).stream().flatMap(List::stream).distinct()
			.map(Pattern::quote).collect(Collectors.joining("|"));
		if (names.isEmpty()) {
			return query;
		}
		var regionWord = Pattern.compile("(?<![\\p{L}\\p{N}])(?:" + names
			+ ")(?:에서|으로|까지|부터|에|로|의)?(?![\\p{L}\\p{N}])");
		String remaining = regionWord.matcher(query).replaceAll("").strip().replaceAll("\\s+", " ");
		if (remaining.isBlank()) {
			return query;
		}
		return remaining;
	}

	private static List<String> variants(String name) {
		String stem = SUFFIXES.stream()
			.filter(suffix -> name.endsWith(suffix) && name.length() - suffix.length() >= 2)
			.findFirst().map(suffix -> name.substring(0, name.length() - suffix.length()))
			.orElse(name);
		return Stream.concat(Stream.of(name, stem), SUFFIXES.stream().map(stem::concat)).distinct().toList();
	}
}
