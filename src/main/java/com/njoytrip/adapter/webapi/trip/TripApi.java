package com.njoytrip.adapter.webapi.trip;

import com.njoytrip.adapter.webapi.trip.dto.TripMapper;
import com.njoytrip.adapter.webapi.trip.dto.request.TripCreateRequest;
import com.njoytrip.adapter.webapi.trip.dto.request.TripUpdateRequest;
import com.njoytrip.adapter.webapi.trip.dto.response.TripCreateResponse;
import com.njoytrip.adapter.webapi.trip.dto.response.TripPlanPageResponse;
import com.njoytrip.adapter.webapi.trip.dto.response.TripPlanResponse;
import com.njoytrip.application.trip.TripModifyService;
import com.njoytrip.application.trip.TripQueryService;
import com.njoytrip.application.trip.TripUpdateCommand;
import com.njoytrip.domain.trip.Trip;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/trips")
public class TripApi {
    private final TripQueryService tripQueryService;
    private final TripModifyService tripModifyService;

    @PostMapping("/plans")
    public ResponseEntity<TripCreateResponse> create(
            @AuthenticationPrincipal Long memberId,
            @RequestBody TripCreateRequest request
    ) {
        Trip trip = tripModifyService.create(memberId, request.title(), request.startDate(), request.endDate());
        return ResponseEntity.status(HttpStatus.CREATED).body(TripMapper.toCreateResponse(trip));
    }

    @GetMapping("/plans/{planId}")
    public TripPlanResponse findPlan(
            @PathVariable Long planId,
            @AuthenticationPrincipal Long memberId
    ) {
        Trip trip = tripQueryService.findPlan(planId, memberId);
        return TripMapper.toPlanResponse(trip);
    }

    @GetMapping("/plans")
    public TripPlanPageResponse findPlans(@AuthenticationPrincipal Long memberId, @PageableDefault(size = 20) Pageable pageable) {
        Page<TripPlanResponse> page = tripQueryService.findPlans(memberId, pageable).map(TripMapper::toPlanResponse);
        return TripPlanPageResponse.from(page);
    }

    @PatchMapping("/plans/{planId}")
    public ResponseEntity<Void> update(
            @PathVariable Long planId,
            @AuthenticationPrincipal Long memberId,
            @RequestBody TripUpdateRequest request
    ) {
        TripUpdateCommand command = new TripUpdateCommand(request.getTitle(), request.getStartDate(), request.isStartDateProvided(), request.getEndDate(), request.isEndDateProvided());
        tripModifyService.update(planId, memberId, command);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/plans/{planId}")
    public ResponseEntity<Void> delete(
            @PathVariable Long planId,
            @AuthenticationPrincipal Long memberId

    ){
        tripModifyService.delete(planId,memberId);
        return ResponseEntity.noContent().build();
    }

}