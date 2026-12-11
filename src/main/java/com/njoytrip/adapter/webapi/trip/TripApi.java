package com.njoytrip.adapter.webapi.trip;

import com.njoytrip.adapter.webapi.trip.dto.TripMapper;
import com.njoytrip.adapter.webapi.trip.dto.request.TripCreateRequest;
import com.njoytrip.adapter.webapi.trip.dto.response.TripCreateResponse;
import com.njoytrip.application.auth.TokenErrorCode;
import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.provider.TripCreator;
import com.njoytrip.domain.trip.Trip;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/trips")
public class TripApi {
    private final TripCreator tripCreator;

    @PostMapping("/plans")
    public ResponseEntity<TripCreateResponse> create(
            @AuthenticationPrincipal Long memberId,
            @RequestBody TripCreateRequest request
    ) {
        Trip trip = tripCreator.create(memberId, request.title(), request.startDate(), request.endDate());
        return ResponseEntity.status(HttpStatus.CREATED).body(TripMapper.toCreateResponse(trip));
    }
}
