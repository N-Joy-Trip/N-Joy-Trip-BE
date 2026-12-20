package com.njoytrip.application.attraction;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.njoytrip.application.attraction.provider.AttractionSearch;
import com.njoytrip.application.attraction.required.AttractionSearchIndex;
import com.njoytrip.domain.attraction.enums.AttractionType;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "attraction.search.enabled", havingValue = "true")
class AttractionSearchQueryService implements AttractionSearch {

	private final AttractionSearchIndex searchIndex;

	@Override
	public Page find(Criteria criteria) {
		return searchIndex.find(criteria);
	}

	@Override
	public List<Result> suggest(String query, AttractionType type) {
		String keyword = query.strip();
		if (keyword.length() < 2) {
			return List.of();
		}
		return searchIndex.suggest(keyword, type);
	}
}
