package com.njoytrip.application.trip;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.trip.Trip;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class TripQueryService {
    private final TripRepository tripRepository;

    public Trip findPlan(Long planId, Long memberId) {
        return tripRepository.findByIdAndMemberId(planId, memberId).orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_NOT_FOUND));
    }

    public List<Trip> findPlans(Long memberId) {
        return tripRepository.findAllByMemberId(memberId);
    }
}
