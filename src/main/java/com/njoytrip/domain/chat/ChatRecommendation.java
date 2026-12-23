package com.njoytrip.domain.chat;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.njoytrip.domain.attraction.enums.AttractionType;

@JsonIgnoreProperties("evidence")
public record ChatRecommendation(long attractionId, String name, String address, String imageUrl, AttractionType type,
	double latitude, double longitude, String summary, Double distanceKm) {

	public ChatRecommendation(long attractionId, String name, String address, String imageUrl, AttractionType type,
		double latitude, double longitude, String summary) {
		this(attractionId, name, address, imageUrl, type, latitude, longitude, summary, null);
	}
}
