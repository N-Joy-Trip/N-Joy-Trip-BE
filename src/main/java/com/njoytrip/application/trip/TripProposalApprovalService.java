package com.njoytrip.application.trip;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.attraction.OperatingInfoAssessment;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.provider.TripProposalApprover;
import com.njoytrip.application.trip.required.TripProposalRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.VisitAvailability;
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
	private final OperatingInfoAssessment operatingInfoAssessment;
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
		var removedPlaceIds = proposal.getPlaces().stream().filter(TripProposalPlace::isRemovalRequested)
			.map(place -> place.getVisit().sourcePlaceId()).collect(Collectors.toSet());
		String operatingInfoWarning = verifyLatestOperatingInfo(proposal, visits);
		places.applyProposal(trip, visits, removedPlaceIds);
		proposal.apply(LocalDateTime.now().truncatedTo(ChronoUnit.MICROS), trip.getRevision(), operatingInfoWarning);
		return result(proposal, planId);
	}

	private String verifyLatestOperatingInfo(TripProposal proposal, List<Visit> visits) {
		var existing = proposal.getPlaces().stream().filter(place -> !place.isProposed())
			.map(TripProposalPlace::getVisit).filter(visit -> visit.sourcePlaceId() != null)
			.collect(Collectors.toMap(Visit::sourcePlaceId, Function.identity()));
		var operatingWarnings = new LinkedHashSet<String>();
		var toVerify = visits.stream().filter(visit -> hasTime(visit) || visit.sourcePlaceId() == null
			|| movedToDifferentDay(existing.get(visit.sourcePlaceId()), visit)).toList();
		var operatingInfo = new HashMap<Long, OperatingInfo>();
		for (long attractionId : toVerify.stream().map(Visit::attractionId).distinct().sorted().toList()) {
			var attraction = attractions.findForDetailsUpdate(attractionId)
				.orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_PROPOSAL_UNAVAILABLE));
			operatingInfo.put(attractionId, attraction.getOperatingInfo());
		}
		for (var visit : toVerify) {
			var info = operatingInfo.get(visit.attractionId());
			var availability = operatingInfoAssessment.verifyCached(info, visit.visitDate(), visit.startTime(), visit.endTime());
			if (availability == VisitAvailability.INVALID_TIME) {
				throw new BusinessException(TripErrorCode.TRIP_PROPOSAL_UNAVAILABLE);
			}
			if (!availability.canSchedule()) {
				operatingWarnings.add(availability.operatingWarning(visit.name()));
			}
		}
		return operatingWarnings.isEmpty() ? null : String.join(" ", operatingWarnings);
	}

	private static boolean hasTime(Visit visit) {
		return visit.startTime() != null || visit.endTime() != null;
	}

	private static boolean movedToDifferentDay(Visit source, Visit visit) {
		return source != null && source.attractionId() == visit.attractionId()
			&& !Objects.equals(source.visitDate(), visit.visitDate());
	}

	private Approval result(TripProposal proposal, long planId) {
		return new Approval(proposal.getId(), planId, proposal.getStatus(), proposal.getAppliedRevision(),
			proposal.getAppliedAt(), proposal.getOperatingInfoWarning());
	}
}
