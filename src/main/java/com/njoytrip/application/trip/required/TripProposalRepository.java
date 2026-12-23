package com.njoytrip.application.trip.required;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import com.njoytrip.domain.trip.TripProposal;

public interface TripProposalRepository extends Repository<TripProposal, Long> {

	TripProposal saveAndFlush(TripProposal proposal);

	@Query("""
		select distinct p from TripProposal p join fetch p.places
		where p.trip.id = :tripId and p.trip.memberId = :memberId and p.status = APPLIED
		order by p.appliedAt desc nulls last, p.id desc
		""")
	List<TripProposal> findAppliedWithPlaces(long tripId, long memberId);

	Optional<TripProposal> findByIdAndTrip_IdAndTrip_MemberId(long id, long tripId, long memberId);
}
