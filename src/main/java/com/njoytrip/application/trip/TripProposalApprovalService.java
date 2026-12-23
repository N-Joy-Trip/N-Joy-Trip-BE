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
		var unconfirmedPlaces = new LinkedHashSet<String>();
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
			boolean moved = movedToDifferentDay(existing.get(visit.sourcePlaceId()), visit);
			var availability = !moved && !hasTime(visit) ? VisitAvailability.INVALID_TIME
				: operatingInfoAssessment.verifyCached(info, visit.visitDate(), visit.startTime(), visit.endTime());
			if (availability == VisitAvailability.NEEDS_CONFIRMATION && moved) {
				unconfirmedPlaces.add(visit.name());
			} else if (!availability.canSchedule()) {
				throw new BusinessException(TripErrorCode.TRIP_PROPOSAL_UNAVAILABLE);
			}
		}
		return unconfirmedPlaces.isEmpty() ? null
			: String.join(", ", unconfirmedPlaces) + "의 운영정보를 확인하지 못했어요. 방문 전에 운영시간과 휴무일을 확인해 주세요.";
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
