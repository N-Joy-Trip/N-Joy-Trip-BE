package com.njoytrip.application.trip.provider;

import java.util.List;

import com.njoytrip.domain.trip.TripProposal.Status;
import com.njoytrip.domain.trip.TripProposalPlace.Visit;

public interface TripProposalFinder {

	Preview find(long memberId, long planId, long proposalId);

	record Preview(long proposalId, long planId, long baseRevision, Status status, List<Visit> before, List<Visit> after, String operatingInfoWarning) {}
}
