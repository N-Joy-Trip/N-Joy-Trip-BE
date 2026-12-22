package com.njoytrip.application.trip;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.required.TripPlaceRepository;
import com.njoytrip.domain.trip.TripPlace;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class TripPlaceQueryService {
    private final TripQueryService tripQueryService;
    private final TripPlaceRepository tripPlaceRepository;

    public List<TripPlace> findPlaces(Long planId, Long memberId) {
        tripQueryService.findPlan(planId, memberId);
        return tripPlaceRepository.findItinerary(planId);
    }

    public String findMemo(Long planId, Long memberId, Long placeId) {
        tripQueryService.findPlan(planId, memberId);
        TripPlace place = tripPlaceRepository.findByIdAndTripId(placeId, planId)
                .orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_PLACE_NOT_FOUND));
        return place.requireMemo();
    }
}
