package com.njoytrip.adapter.webapi.trip.dto.response;

import org.springframework.data.domain.Page;

import java.util.List;

public record TripPlanPageResponse(
        List<TripPlanResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages

) {
    public static TripPlanPageResponse from(Page<TripPlanResponse> page) {
        return new TripPlanPageResponse(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
