package com.njoytrip.domain.chat;

import com.njoytrip.domain.attraction.enums.AttractionType;

public record ChatRecommendation(long attractionId, String name, String address, String imageUrl, AttractionType type,
	double latitude, double longitude, String evidence) {
}
