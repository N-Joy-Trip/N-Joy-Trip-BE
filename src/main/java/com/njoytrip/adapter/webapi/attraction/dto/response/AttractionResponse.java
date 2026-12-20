package com.njoytrip.adapter.webapi.attraction.dto.response;

import java.util.List;

import com.njoytrip.application.attraction.AttractionDetails.Fact;
import com.njoytrip.domain.attraction.enums.AttractionType;

public record AttractionResponse(
	Long id,
	String contentId,
	String name,
	String description,
	String imageUrl,
	AttractionType type,
	Double latitude,
	Double longitude,
	String address,
	String operatingHours,
	String closedDays,
	String phoneNumber,
	Boolean parkingAvailable,
	List<Fact> operatingFacts,
	List<ArticleResponse> articles
) {
}
