package com.njoytrip.application.attraction;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.application.attraction.required.AttractionSearchIndex;
import com.njoytrip.application.attraction.required.AttractionVectorSearchIndex;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.enums.AttractionType;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "attraction.search.enabled", havingValue = "true")
class AttractionCandidateQueryService implements AttractionCandidateFinder {

	private static final int RRF_CONSTANT = 60;

	private final AttractionSearchIndex keywordIndex;
	private final Optional<AttractionVectorSearchIndex> vectorIndex;
	private final AttractionRepository attractionRepository;

	@Override
	public List<Attraction> findCandidates(Criteria criteria) {
		int size = Math.max(20, criteria.limit() * 3);
		List<Long> keywordIds = keywordIndex.findCandidateIds(criteria, size);
		var scores = new LinkedHashMap<Long, Double>();
		addScores(scores, keywordIds, 1);
		int vectorWeight = criteria.ranking().vectorWeight();
		if (vectorWeight > 0) {
			addScores(scores, vectorIds(criteria, size), vectorWeight);
		}
		if (scores.isEmpty()) {
			return List.of();
		}

		var byId = attractionRepository.findAllByIdIn(scores.keySet()).stream()
			.collect(Collectors.toMap(Attraction::getId, Function.identity()));
		var regionTerms = AttractionRegion.searchTerms(criteria.region());
		return scores.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
			.map(entry -> byId.get(entry.getKey()))
			.filter(Objects::nonNull)
			.filter(attraction -> attraction.getType() != AttractionType.FESTIVAL)
			.filter(attraction -> criteria.type() == null || attraction.getType() == criteria.type())
			.filter(attraction -> AttractionRegion.matches(attraction.getAddress(), regionTerms))
			.filter(attraction -> !criteria.parkingRequired() || hasParking(attraction))
			.limit(criteria.limit())
			.toList();
	}

	private boolean hasParking(Attraction attraction) {
		var info = attraction.getOperatingInfo();
		return info != null && Boolean.TRUE.equals(info.parkingAvailable());
	}

	private List<Long> vectorIds(Criteria criteria, int size) {
		try {
			return vectorIndex.map(index -> index.findCandidateIds(criteria, size)).orElseGet(List::of);
		} catch (AttractionVectorSearchIndex.Unavailable exception) {
			log.warn("관광지 벡터 검색 실패. 키워드 결과를 사용합니다. cause={}",
				exception.getCause().getClass().getSimpleName());
			return List.of();
		}
	}

	private void addScores(Map<Long, Double> scores, List<Long> ids, int weight) {
		var uniqueIds = ids.stream().distinct().toList();
		for (int i = 0; i < uniqueIds.size(); i++) {
			scores.merge(uniqueIds.get(i), (double) weight / (RRF_CONSTANT + i + 1), Double::sum);
		}
	}
}
