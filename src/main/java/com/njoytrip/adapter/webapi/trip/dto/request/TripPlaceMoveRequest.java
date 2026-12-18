package com.njoytrip.adapter.webapi.trip.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;

public record TripPlaceMoveRequest(
        @NotNull @Positive Long placeId,
        @JsonProperty(required = true) LocalDate visitDate,
        @Positive Long beforePlaceId
) {
}
