package com.njoytrip.application.trip;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.provider.TripProposalApprover;
import com.njoytrip.application.trip.required.TripProposalRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.trip.TripProposal;
import com.njoytrip.domain.trip.TripProposal.Status;
import com.njoytrip.domain.trip.TripProposalPlace;
import com.njoytrip.domain.trip.TripProposalPlace.Visit;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
class TripProposalApprovalService implements TripProposalApprover {

	private final TripRepository trips;
	private final TripProposalRepository proposals;
	private final AttractionRepository attractions;
	private final TripPlaceModifyService places;

	@Override
	public Approval approve(long memberId, long planId, long proposalId) {
		// All edits and approvals for this trip acquire the same row lock first.
		var trip = trips.findLockedByIdAndMemberId(planId, memberId)
			.orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_NOT_FOUND));
		var proposal = proposals.findByIdAndTrip_IdAndTrip_MemberId(proposalId, planId, memberId)
			.orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_PROPOSAL_NOT_FOUND));
		if (proposal.getStatus() == Status.APPLIED) {
			return result(proposal, planId);
		}
		if (trip.getRevision() != proposal.getBaseRevision()) {
			throw new BusinessException(TripErrorCode.TRIP_PROPOSAL_STALE);
		}

		var visits = proposal.getPlaces().stream().filter(TripProposalPlace::isProposed)
			.map(TripProposalPlace::getVisit).toList();
		verifyLatestOperatingInfo(visits);
		places.applyProposal(trip, visits);
		proposal.apply(LocalDateTime.now().truncatedTo(ChronoUnit.MICROS), trip.getRevision());
		return result(proposal, planId);
	}

	private void verifyLatestOperatingInfo(List<Visit> visits) {
		var timed = visits.stream().filter(visit -> visit.startTime() != null || visit.endTime() != null).toList();
		var operatingInfo = new HashMap<Long, OperatingInfo>();
		for (long attractionId : timed.stream().map(Visit::attractionId).distinct().sorted().toList()) {
			var attraction = attractions.findForDetailsUpdate(attractionId)
				.orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_PROPOSAL_UNAVAILABLE));
			operatingInfo.put(attractionId, attraction.getOperatingInfo());
		}
		for (var visit : timed) {
			var availability = OperatingInfo.verifyVisit(operatingInfo.get(visit.attractionId()), visit.visitDate(),
				visit.startTime(), visit.endTime());
			if (!availability.canSchedule()) {
				throw new BusinessException(TripErrorCode.TRIP_PROPOSAL_UNAVAILABLE);
			}
		}
	}

	private Approval result(TripProposal proposal, long planId) {
		return new Approval(proposal.getId(), planId, proposal.getStatus(), proposal.getAppliedRevision(), proposal.getAppliedAt());
	}
}
