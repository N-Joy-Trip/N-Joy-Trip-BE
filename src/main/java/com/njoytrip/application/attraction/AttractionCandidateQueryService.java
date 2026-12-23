package com.njoytrip.application.attraction;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.application.attraction.required.AttractionSearchIndex;
import com.njoytrip.application.attraction.required.AttractionVectorSearchIndex;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.enums.AttractionType;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "attraction.search.enabled", havingValue = "true")
class AttractionCandidateQueryService implements AttractionCandidateFinder {

	private static final int RRF_CONSTANT = 60;
	private static final Pattern CAFE_EVIDENCE = Pattern.compile("카페|커피|caf[eé]|coffee", Pattern.CASE_INSENSITIVE);

	private final AttractionSearchIndex keywordIndex;
	private final Optional<AttractionVectorSearchIndex> vectorIndex;
	private final AttractionRepository attractionRepository;

	@Override
	public List<Attraction> findCandidates(Criteria criteria) {
		var resolved = criteria.nearbyPlace() == null ? criteria : criteria.around(resolveNearbyPlace(criteria));
		return search(resolved);
	}

	@Override
	public List<NearbyAttraction> findNearby(Criteria criteria) {
		var spatial = criteria.around(resolveNearbyPlace(criteria));
		return search(spatial).stream()
			.map(place -> new NearbyAttraction(place, spatial.distanceKm(place.getCoordinate()))).toList();
	}

	private Coordinate resolveNearbyPlace(Criteria criteria) {
		String name = criteria.nearbyPlace();
		var lookup = new Criteria(name, criteria.region(), null, 10, false, Ranking.PLACE_NAME);
		var matches = AttractionNames.match(search(lookup), Attraction::getName, name);
		if (matches.size() != 1) {
			throw new NearbyPlaceUnavailable();
		}
		return matches.getFirst().getCoordinate();
	}

	private List<Attraction> search(Criteria criteria) {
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
		var candidates = scores.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
			.map(entry -> byId.get(entry.getKey()))
			.filter(Objects::nonNull)
			.filter(attraction -> attraction.getType() != AttractionType.FESTIVAL)
			.filter(attraction -> criteria.type() == null || attraction.getType() == criteria.type())
			.filter(attraction -> AttractionRegion.matches(attraction.getAddress(), regionTerms))
			.filter(attraction -> !criteria.parkingRequired() || hasParking(attraction))
			.filter(attraction -> !criteria.cafeRequested() || isCafe(attraction))
			.filter(attraction -> criteria.center() == null || criteria.includes(attraction.getCoordinate()));
		if (criteria.center() != null && criteria.ranking() == Ranking.NEAREST) {
			candidates = candidates.sorted(Comparator.comparingDouble(place -> criteria.distanceKm(place.getCoordinate())));
		}
		return candidates.limit(criteria.limit()).toList();
	}

	private static boolean isCafe(Attraction attraction) {
		return CAFE_EVIDENCE.matcher(attraction.getName()).find()
			|| (attraction.getDescription() != null && CAFE_EVIDENCE.matcher(attraction.getDescription()).find());
	}

	private boolean hasParking(Attraction attraction) {
		var info = attraction.getOperatingInfo();
		return info != null && Boolean.TRUE.equals(info.parkingAvailable());
	}

	private List<Long> vectorIds(Criteria criteria, int size) {
		try {
			return vectorIndex.map(index -> criteria.center() == null ? index.findCandidateIds(criteria, size)
				: index.findCandidateIds(criteria, size, spatialIds(criteria.center()))).orElseGet(List::of);
		} catch (AttractionVectorSearchIndex.Unavailable exception) {
			log.warn("관광지 벡터 검색 실패. 키워드 결과를 사용합니다. cause={}",
				exception.getCause().getClass().getSimpleName());
			return List.of();
		}
	}

	private List<Long> spatialIds(Coordinate center) {
		double latSpan = Criteria.NEARBY_RADIUS_KM / 110.0;
		double farthestLatitude = Math.min(90, Math.abs(center.latitude()) + latSpan);
		double lonSpan = latSpan / Math.cos(Math.toRadians(farthestLatitude));
		double west = center.longitude() - lonSpan;
		double east = center.longitude() + lonSpan;
		// The bounding box only narrows the ANN search. The final radius check uses both actual coordinates.
		boolean wraps = west < -180 || east > 180;
		return attractionRepository.findIdsInsideBounds(center.latitude() - latSpan, center.latitude() + latSpan,
			wraps ? -180 : west, wraps ? 180 : east);
	}

	private void addScores(Map<Long, Double> scores, List<Long> ids, int weight) {
		var uniqueIds = ids.stream().distinct().toList();
		for (int i = 0; i < uniqueIds.size(); i++) {
			scores.merge(uniqueIds.get(i), (double) weight / (RRF_CONSTANT + i + 1), Double::sum);
		}
	}
}
