package com.njoytrip.adapter.webapi.trip.dto.response;

import java.time.LocalDate;

public record TripPlanResponse(
        Long id,
        String title,
        LocalDate startDate,
        LocalDate endDate
) {
}
