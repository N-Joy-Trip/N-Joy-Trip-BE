package com.njoytrip.adapter.integration.batch.article;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.njoytrip.application.attraction.required.AttractionArticleRepository;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.AttractionArticle;

class AttractionArticleMatcher {

	private final AttractionArticleRepository links;
	private final Map<String, MatchablePlace> placesByName;

	AttractionArticleMatcher(AttractionArticleRepository links, AttractionRepository attractions) {
		this.links = links;
		var byName = attractions.findAll().stream()
			.filter(attraction -> attraction.getType().isSupported())
			.collect(Collectors.groupingBy(attraction -> compact(attraction.getName())));
		this.placesByName = byName.entrySet().stream()
			.filter(entry -> entry.getKey().length() >= 3 && entry.getValue().size() == 1)
			.collect(Collectors.toMap(Map.Entry::getKey, entry -> {
				Attraction attraction = entry.getValue().getFirst();
				return new MatchablePlace(attraction, locality(attraction.getAddress()));
			}));
	}

	void link(Article article, List<String> headings) {
		String title = compact(article.getTitle());
		Set<String> headingNames = headings.stream().map(AttractionArticleMatcher::compact).collect(Collectors.toSet());
		for (var entry : placesByName.entrySet()) {
			String name = entry.getKey();
			MatchablePlace place = entry.getValue();
			if (!headingNames.contains(name) && !matchesTitle(title, name, place.locality())) {
				continue;
			}
			Attraction attraction = place.attraction();
			if (!links.existsByAttractionIdAndArticleId(attraction.getId(), article.getId())) {
				links.save(AttractionArticle.create(attraction, article));
			}
		}
	}

	private boolean matchesTitle(String title, String name, String locality) {
		return name.length() >= 5 && !locality.isEmpty() && title.contains(name) && title.contains(locality);
	}

	private String locality(String address) {
		String[] parts = address.strip().split("\\s+", 3);
		if (parts.length < 2) {
			return "";
		}
		String cityOrDistrict = parts[1];
		if (cityOrDistrict.length() > 2 && "시군구".indexOf(cityOrDistrict.charAt(cityOrDistrict.length() - 1)) >= 0) {
			return cityOrDistrict.substring(0, cityOrDistrict.length() - 1);
		}
		return cityOrDistrict;
	}

	private record MatchablePlace(Attraction attraction, String locality) {
	}

	private static String compact(String value) {
		return value.replaceAll("\\s+", "");
	}
}
