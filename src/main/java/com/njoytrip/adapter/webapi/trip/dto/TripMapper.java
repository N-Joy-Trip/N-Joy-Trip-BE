package com.njoytrip.adapter.webapi.trip.dto;

import com.njoytrip.adapter.webapi.attraction.dto.AttractionMapper;
import com.njoytrip.adapter.webapi.trip.dto.response.TripCreateResponse;
import com.njoytrip.adapter.webapi.trip.dto.response.TripPlaceAddResponse;
import com.njoytrip.adapter.webapi.trip.dto.response.TripPlanResponse;
import com.njoytrip.adapter.webapi.trip.dto.response.TripPlaceResponse;
import com.njoytrip.domain.trip.Trip;
import com.njoytrip.domain.trip.TripPlace;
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

    public static TripPlaceResponse toPlaceResponse(TripPlace tripPlace) {
        return new TripPlaceResponse(tripPlace.getId(), tripPlace.getVisitDate(), tripPlace.getMemo(),
                AttractionMapper.toSummaryResponse(tripPlace.getAttraction()));
    }

    public static TripPlaceAddResponse toPlaceAddResponse(TripPlace tripPlace) {
        return new TripPlaceAddResponse(tripPlace.getId());
    }

}
