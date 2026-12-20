package com.njoytrip.adapter.webapi.trip.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TripPlaceMemoUpdateRequest(
        @NotNull @Size(max = 2000) String memo
) {
}
