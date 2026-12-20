package com.njoytrip.adapter.webapi.attraction.dto.request;

import java.util.Objects;
import java.util.stream.Stream;

import com.njoytrip.application.attraction.provider.AttractionSearch.Area;
import com.njoytrip.application.attraction.provider.AttractionSearch.Criteria;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.common.CommonErrorCode;
import com.njoytrip.domain.attraction.enums.AttractionType;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record AttractionSearchRequest(
	@Size(max = 100) String q,
	AttractionType type,
	Double north,
	Double south,
	Double east,
	Double west,
	Double latitude,
	Double longitude,
	@Size(max = 72) String cursor,
	@Min(1) @Max(40) Integer size
) {
	public Criteria toCriteria() {
		return new Criteria(Objects.toString(q, "").strip(), type, area(), cursor,
			Objects.requireNonNullElse(size, 20));
	}

	private Area area() {
		if (Stream.of(north, south, east, west, latitude, longitude).allMatch(Objects::isNull)) {
			return null;
		}
		if (!inRange(north, -90, 90) || !inRange(south, -90, 90) || !inRange(east, -180, 180)
			|| !inRange(west, -180, 180) || south >= north || west >= east
			|| !inRange(latitude, south, north) || !inRange(longitude, west, east)) {
			throw invalidRequest();
		}
		return new Area(north, south, east, west, latitude, longitude);
	}

	private boolean inRange(Double value, double low, double high) {
		return value != null && value >= low && value <= high;
	}

	private BusinessException invalidRequest() {
		return new BusinessException(CommonErrorCode.INVALID_REQUEST);
	}
}
