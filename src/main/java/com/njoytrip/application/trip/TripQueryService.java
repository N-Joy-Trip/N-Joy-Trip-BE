package com.njoytrip.application.trip;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.trip.Trip;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class TripQueryService {
    private final TripRepository tripRepository;

    public Trip findPlan(Long planId, Long memberId) {
        return tripRepository.findByIdAndMemberId(planId, memberId).orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_NOT_FOUND));
    }

    public Page<Trip> findPlans(Long memberId, Pageable pageable) {
        Pageable sortedPageable = PageRequest.of(
                pageable.getPageNumber(),
                Math.min(pageable.getPageSize(), 100),
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );

        return tripRepository.findAllByMemberId(memberId, sortedPageable);
    }
}
