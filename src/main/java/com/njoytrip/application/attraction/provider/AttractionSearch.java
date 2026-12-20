package com.njoytrip.application.attraction.provider;

import java.util.List;

import com.njoytrip.domain.attraction.enums.AttractionType;

public interface AttractionSearch {

	Page find(Criteria criteria);

	List<Result> suggest(String query, AttractionType type);

	record Criteria(String query, AttractionType type, Area area, String cursor, int size) {
	}

	record Area(double north, double south, double east, double west, double latitude, double longitude) {
	}

	record Result(long attractionId, String name, String address, String imageUrl,
		double latitude, double longitude, AttractionType type, Double distanceKm) {
	}

	record Page(List<Result> content, String nextCursor, boolean hasNext) {
	}
}
