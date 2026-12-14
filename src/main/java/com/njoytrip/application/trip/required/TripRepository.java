package com.njoytrip.application.trip.required;

import com.njoytrip.domain.trip.Trip;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

public interface TripRepository extends Repository<Trip, Long> {
    Trip save(Trip trip);

    Optional<Trip> findByIdAndMemberId(Long planId, Long memberId);

    List<Trip> findAllByMemberId(Long memberId);
}
