package com.njoytrip.application.attraction.provider;

import java.util.List;

import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.enums.AttractionType;

public interface AttractionCandidateFinder {

	List<Attraction> findCandidates(Criteria criteria);

	record Criteria(String query, String region, AttractionType type, int limit) {

		public Criteria {
			if (query == null || query.isBlank() || limit < 1 || limit > 20) {
				throw new IllegalArgumentException("검색어와 1~20 사이의 후보 개수가 필요합니다.");
			}
			query = query.strip();
		}
	}
}
