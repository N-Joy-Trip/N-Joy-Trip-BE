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
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/trips")
public class TripApi {
    private static final String BEARER_PREFIX = "Bearer ";

    private final TripCreator tripCreator;
    private final TokenFinder tokenFinder;

    @PostMapping
    public ResponseEntity<TripCreateResponse> create(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody TripCreateRequest request
    ) {
        Long memberId = resolveMemberId(authorization);
        Trip trip = tripCreator.create(memberId, request.title(), request.startDate(), request.endDate());

        return ResponseEntity.status(HttpStatus.CREATED).body(TripMapper.toCreateResponse(trip));
    }

    private Long resolveMemberId(String authorization) {
        if (authorization == null || !authorization.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            throw new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED);
        }
        String token = authorization.substring(BEARER_PREFIX.length()).strip();
        return tokenFinder.verifyAccessToken(token).memberId();
    }
}
