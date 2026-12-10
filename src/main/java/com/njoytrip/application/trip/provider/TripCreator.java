package com.njoytrip.application.trip.provider;

import com.njoytrip.domain.trip.Trip;

import java.time.LocalDate;

public interface TripCreator {
    Trip create(Long id, String title, LocalDate startDate, LocalDate endDate);
}
