package com.njoytrip.adapter.webapi.trip;

import com.njoytrip.adapter.webapi.trip.dto.TripMapper;
import com.njoytrip.adapter.webapi.trip.dto.request.TripPlaceAddRequest;
import com.njoytrip.adapter.webapi.trip.dto.request.TripPlaceMoveRequest;
import com.njoytrip.adapter.webapi.trip.dto.response.TripPlaceAddResponse;
import com.njoytrip.adapter.webapi.trip.dto.response.TripPlaceResponse;
import com.njoytrip.application.trip.TripPlaceModifyService;
import com.njoytrip.application.trip.TripPlaceQueryService;
import com.njoytrip.domain.trip.TripPlace;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping("/api/trips/plans/{planId}/places")
public class TripPlaceApi {
    private final TripPlaceModifyService tripPlaceModifyService;

    private final TripPlaceQueryService tripPlaceQueryService;

    @GetMapping
    public ResponseEntity<List<TripPlaceResponse>> findPlaces(
            @PathVariable Long planId, @AuthenticationPrincipal Long memberId
    ) {
        return ResponseEntity.ok(tripPlaceQueryService.findPlaces(planId, memberId).stream()
                .map(TripMapper::toPlaceResponse).toList());
    }

    @PostMapping
    public ResponseEntity<TripPlaceAddResponse> addPlace(
            @PathVariable Long planId,
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody TripPlaceAddRequest request
    ) {
        TripPlace tripPlace = tripPlaceModifyService.addPlace(planId, memberId, request.attractionId());
        return ResponseEntity.status(HttpStatus.CREATED).body(TripMapper.toPlaceAddResponse(tripPlace));
    }

    @DeleteMapping("/{placeId}")
    public ResponseEntity<Void> deletePlace(
            @PathVariable Long planId,
            @PathVariable Long placeId,
            @AuthenticationPrincipal Long memberId
    ) {
        tripPlaceModifyService.deletePlace(planId, memberId, placeId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/order")
    public ResponseEntity<Void> movePlace(
            @PathVariable Long planId,
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody TripPlaceMoveRequest request
    ) {
        tripPlaceModifyService.movePlace(planId, memberId, request.placeId(),
                request.visitDate(), request.beforePlaceId());
        return ResponseEntity.noContent().build();
    }
}
