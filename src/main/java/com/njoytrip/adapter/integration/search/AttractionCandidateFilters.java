package com.njoytrip.adapter.integration.search;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.njoytrip.application.attraction.AttractionRegion;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.domain.attraction.enums.AttractionType;

final class AttractionCandidateFilters {

	private AttractionCandidateFilters() {
	}

	static Map<String, Object> filter(Criteria criteria) {
		List<Object> filters = new ArrayList<>();
		if (criteria.type() != null) {
			filters.add(Map.of("term", Map.of("type", criteria.type().name())));
		}
		for (var terms : AttractionRegion.searchTerms(criteria.region())) {
			filters.add(Map.of("terms", Map.of("addressJamo", terms.stream()
				.map(ElasticsearchAttractionSearch::nameJamo).toList())));
		}
		return Map.of("bool", Map.of("filter", filters,
			"must_not", List.of(Map.of("term", Map.of("type", AttractionType.FESTIVAL.name())))));
	}
}
