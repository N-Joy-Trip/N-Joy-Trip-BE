package com.njoytrip.adapter.webapi.trip.dto.response;

import com.njoytrip.adapter.webapi.attraction.dto.response.AttractionSummaryResponse;
import java.time.LocalDate;

public record TripPlaceResponse(Long id, LocalDate visitDate, String memo, AttractionSummaryResponse attraction) {
}
