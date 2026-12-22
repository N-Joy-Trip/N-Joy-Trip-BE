package com.njoytrip.application.trip;

import java.util.Comparator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.provider.TripProposalFinder;
import com.njoytrip.application.trip.required.TripProposalRepository;
import com.njoytrip.domain.trip.TripProposalPlace;
import com.njoytrip.domain.trip.TripProposalPlace.Visit;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
class TripProposalQueryService implements TripProposalFinder {

	private static final Comparator<Visit> ORDER = Comparator
		.comparing(Visit::visitDate, Comparator.nullsLast(Comparator.naturalOrder())).thenComparingInt(Visit::visitOrder);

	private final TripProposalRepository proposals;

	@Override
	public Preview find(long memberId, long planId, long proposalId) {
		var proposal = proposals.findByIdAndTrip_IdAndTrip_MemberId(proposalId, planId, memberId)
			.orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_PROPOSAL_NOT_FOUND));
		var before = proposal.getPlaces().stream().filter(place -> !place.isProposed())
			.map(TripProposalPlace::getVisit).sorted(ORDER).toList();
		var after = proposal.getPlaces().stream().filter(TripProposalPlace::isProposed)
			.map(TripProposalPlace::getVisit).sorted(ORDER).toList();
		return new Preview(proposalId, planId, proposal.getBaseRevision(), proposal.getStatus(), before, after,
			proposal.getOperatingInfoWarning());
	}
}
