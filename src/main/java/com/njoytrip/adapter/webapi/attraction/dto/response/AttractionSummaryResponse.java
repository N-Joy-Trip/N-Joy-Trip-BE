package com.njoytrip.adapter.webapi.attraction.dto.response;

import com.njoytrip.domain.attraction.enums.AttractionType;

public record AttractionSummaryResponse(
	Long attractionId,
	String name,
	String address,
	String imageUrl,
	Double latitude,
	Double longitude,
	AttractionType type
) {
}
