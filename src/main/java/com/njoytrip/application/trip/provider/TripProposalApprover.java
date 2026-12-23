package com.njoytrip.application.trip.provider;

import java.time.LocalDateTime;

import com.njoytrip.domain.trip.TripProposal.Status;

public interface TripProposalApprover {

	Approval approve(long memberId, long planId, long proposalId);

	record Approval(long proposalId, long planId, Status status, long appliedRevision, LocalDateTime appliedAt, String operatingInfoWarning) {}
}
