package com.njoytrip.application.trip.required;

import java.util.Optional;

import org.springframework.data.repository.Repository;

import com.njoytrip.domain.trip.TripProposal;

public interface TripProposalRepository extends Repository<TripProposal, Long> {

	TripProposal saveAndFlush(TripProposal proposal);

	Optional<TripProposal> findByIdAndTrip_IdAndTrip_MemberId(long id, long tripId, long memberId);
}
