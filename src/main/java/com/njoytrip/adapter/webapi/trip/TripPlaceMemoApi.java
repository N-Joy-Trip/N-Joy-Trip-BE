package com.njoytrip.adapter.webapi.trip;

import com.njoytrip.adapter.webapi.trip.dto.request.TripPlaceMemoCreateRequest;
import com.njoytrip.adapter.webapi.trip.dto.request.TripPlaceMemoUpdateRequest;
import com.njoytrip.adapter.webapi.trip.dto.response.TripPlaceMemoResponse;
import com.njoytrip.application.trip.TripPlaceModifyService;
import com.njoytrip.application.trip.TripPlaceQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/trips/plans/{planId}/places/{placeId}/memo")
public class TripPlaceMemoApi {
    private final TripPlaceModifyService tripPlaceModifyService;
    private final TripPlaceQueryService tripPlaceQueryService;

    @PostMapping
    public ResponseEntity<Void> createMemo(
            @PathVariable Long planId,
            @PathVariable Long placeId,
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody TripPlaceMemoCreateRequest request
    ) {
        tripPlaceModifyService.createMemo(planId, memberId, placeId, request.memo());
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @GetMapping
    public TripPlaceMemoResponse findMemo(
            @PathVariable Long planId,
            @PathVariable Long placeId,
            @AuthenticationPrincipal Long memberId
    ) {
        return new TripPlaceMemoResponse(tripPlaceQueryService.findMemo(planId, memberId, placeId));
    }

    @PatchMapping
    public ResponseEntity<Void> updateMemo(
            @PathVariable Long planId,
            @PathVariable Long placeId,
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody TripPlaceMemoUpdateRequest request
    ) {
        tripPlaceModifyService.updateMemo(planId, memberId, placeId, request.memo());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> deleteMemo(
            @PathVariable Long planId,
            @PathVariable Long placeId,
            @AuthenticationPrincipal Long memberId
    ) {
        tripPlaceModifyService.deleteMemo(planId, memberId, placeId);
        return ResponseEntity.noContent().build();
    }
}
