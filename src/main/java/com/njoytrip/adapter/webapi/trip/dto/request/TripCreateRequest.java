package com.njoytrip.adapter.webapi.trip.dto.request;

import java.time.LocalDate;

public record TripCreateRequest(
        String title,
        LocalDate startDate,
        LocalDate endDate
){}
