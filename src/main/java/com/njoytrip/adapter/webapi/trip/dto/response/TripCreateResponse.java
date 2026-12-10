package com.njoytrip.adapter.webapi.trip.dto.response;

import java.time.LocalDate;

public record TripCreateResponse (
        Long id,
        String title,
        LocalDate startDate,
        LocalDate endDate
){
}
