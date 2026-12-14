package com.njoytrip.adapter.webapi.attraction.dto.request;

import java.util.List;

import com.njoytrip.domain.attraction.enums.AttractionType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AttractionUpdateRequest(
	@NotBlank @Size(max = 200) String name,
	String description,
	@Size(max = 2048) String imageUrl,
	@NotNull AttractionType type,
	@NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
	@NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
	@NotBlank @Size(max = 500) String address,
	@Size(max = 500) String operatingHours,
	@Size(max = 500) String closedDays,
	@Size(max = 100) String phoneNumber,
	Boolean parkingAvailable,
	@NotNull List<@NotNull @Valid ArticleCreateRequest> articles
) {
}
