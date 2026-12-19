package com.njoytrip.application.trip.required;

import com.njoytrip.domain.trip.Trip;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.Repository;

import java.util.Optional;

public interface TripRepository extends Repository<Trip, Long> {
    Trip save(Trip trip);
    void delete(Trip trip);
    Optional<Trip> findByIdAndMemberId(Long planId, Long memberId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Trip> findLockedByIdAndMemberId(Long planId, Long memberId);

    Page<Trip> findAllByMemberId(Long memberId, Pageable pageable);

}
