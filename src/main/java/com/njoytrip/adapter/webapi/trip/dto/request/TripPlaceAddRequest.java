package com.njoytrip.adapter.webapi.trip.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record TripPlaceAddRequest(
        @NotNull @Positive Long attractionId
) {
}
