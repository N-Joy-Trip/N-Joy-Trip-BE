package com.njoytrip.adapter.webapi.trip;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.njoytrip.application.trip.provider.TripProposalApprover;
import com.njoytrip.application.trip.provider.TripProposalApprover.Approval;
import com.njoytrip.application.trip.provider.TripProposalFinder;
import com.njoytrip.application.trip.provider.TripProposalFinder.Preview;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/trips/plans/{planId}/proposals")
public class TripProposalApi {

	private final TripProposalFinder proposals;
	private final TripProposalApprover approver;

	@PostMapping("/{proposalId}/approval")
	public ResponseEntity<Approval> approve(@AuthenticationPrincipal Long memberId, @PathVariable long planId,
		@PathVariable long proposalId) {
		return ResponseEntity.ok(approver.approve(memberId, planId, proposalId));
	}

	@GetMapping("/{proposalId}")
	public ResponseEntity<Preview> find(@AuthenticationPrincipal Long memberId, @PathVariable long planId,
		@PathVariable long proposalId) {
		return ResponseEntity.ok(proposals.find(memberId, planId, proposalId));
	}
}
