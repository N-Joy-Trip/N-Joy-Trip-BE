package com.njoytrip.adapter.webapi.trip.dto;

import com.njoytrip.adapter.webapi.trip.dto.response.TripCreateResponse;
import com.njoytrip.adapter.webapi.trip.dto.response.TripPlanResponse;
import com.njoytrip.domain.trip.Trip;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TripMapper {
    public static TripCreateResponse toCreateResponse(Trip trip) {
        return new TripCreateResponse(trip.getId());
    }

    public static TripPlanResponse toPlanResponse(Trip trip) {
        return new TripPlanResponse(trip.getId(), trip.getTitle(), trip.getStartDate(), trip.getEndDate());
    }


}
