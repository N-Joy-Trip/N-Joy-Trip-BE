package com.njoytrip.application.trip.required;

import com.njoytrip.domain.trip.Trip;
import org.springframework.data.repository.Repository;

public interface TripRepository extends Repository<Trip, Long> {
    Trip save(Trip trip);
}
