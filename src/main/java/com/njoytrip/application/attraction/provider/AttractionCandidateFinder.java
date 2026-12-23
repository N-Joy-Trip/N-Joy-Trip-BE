package com.njoytrip.application.attraction.provider;

import java.util.List;
import java.util.Objects;

import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.enums.AttractionType;

public interface AttractionCandidateFinder {

	List<Attraction> findCandidates(Criteria criteria);

	List<NearbyAttraction> findNearby(Criteria criteria);

	record NearbyAttraction(Attraction attraction, double distanceKm) {}

	class NearbyPlaceUnavailable extends RuntimeException {}

	enum Ranking {
		PLACE_NAME(0), BALANCED(1), SEMANTIC(2), NEAREST(0);

		private final int vectorWeight;

		Ranking(int vectorWeight) {
			this.vectorWeight = vectorWeight;
		}

		public int vectorWeight() {
			return vectorWeight;
		}
	}

	record Criteria(String query, String region, AttractionType type, int limit, boolean parkingRequired,
		Ranking ranking, String nearbyPlace, Coordinate center, boolean cafeRequested) {

		public static final int NEARBY_RADIUS_KM = 2;

		public Criteria(String query, String region, AttractionType type, int limit, boolean parkingRequired, Ranking ranking) {
			this(query, region, type, limit, parkingRequired, ranking, null, null, false);
		}

		public Criteria around(Coordinate coordinate) {
			return new Criteria(query, region, type, limit, parkingRequired, ranking, null, coordinate, cafeRequested);
		}

		public boolean includes(Coordinate coordinate) {
			if (center == null) {
				return true;
			}
			return distanceKm(coordinate) <= NEARBY_RADIUS_KM;
		}

		public double distanceKm(Coordinate coordinate) {
			double lat = Math.toRadians(center.latitude());
			double targetLat = Math.toRadians(coordinate.latitude());
			double halfLat = Math.sin((targetLat - lat) / 2);
			double halfLon = Math.sin(Math.toRadians(coordinate.longitude() - center.longitude()) / 2);
			double a = halfLat * halfLat + Math.cos(lat) * Math.cos(targetLat) * halfLon * halfLon;
			return 12_742 * Math.asin(Math.sqrt(Math.min(1, a)));
		}

		public Criteria(String query, String region, AttractionType type, int limit) {
			this(query, region, type, limit, false);
		}

		public Criteria(String query, String region, AttractionType type, int limit, boolean parkingRequired) {
			this(query, region, type, limit, parkingRequired, Ranking.BALANCED);
		}

		public Criteria {
			if (query == null || query.isBlank() || limit < 1 || limit > 20) {
				throw new IllegalArgumentException("검색어와 1~20 사이의 후보 개수가 필요합니다.");
			}
			query = query.strip();
			Objects.requireNonNull(ranking);
		}
	}
}
