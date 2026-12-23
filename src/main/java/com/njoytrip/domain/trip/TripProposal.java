package com.njoytrip.domain.trip;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.LongFunction;

import com.njoytrip.domain.attraction.Attraction;

import com.njoytrip.domain.AbstractEntity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "trip_proposal")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TripProposal extends AbstractEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "trip_id", nullable = false)
	private Trip trip;

	@Column(nullable = false)
	private long baseRevision;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, length = 20)
	private Status status;

	private LocalDateTime appliedAt;

	private Long appliedRevision;

	@Column(columnDefinition = "TEXT")
	private String operatingInfoWarning;

	@OneToMany(mappedBy = "proposal", cascade = CascadeType.PERSIST)
	private List<TripProposalPlace> places = new ArrayList<>();

	public static TripProposal create(Trip trip, List<TripProposalPlace.Visit> before, List<TripProposalPlace.Visit> after, LongFunction<Attraction> attractionReference) {
		return create(trip, before, after, Set.of(), attractionReference);
	}

	public static TripProposal create(Trip trip, List<TripProposalPlace.Visit> before, List<TripProposalPlace.Visit> after,
		Set<Long> removedPlaceIds, LongFunction<Attraction> attractionReference) {
		var proposal = new TripProposal();
		proposal.trip = trip;
		proposal.baseRevision = trip.getRevision();
		proposal.status = Status.PENDING_APPROVAL;
		before.forEach(visit -> proposal.places.add(new TripProposalPlace(proposal, false,
			visit.sourcePlaceId() != null && removedPlaceIds.contains(visit.sourcePlaceId()),
			visit, attractionReference.apply(visit.attractionId()))));
		after.forEach(visit -> proposal.places.add(new TripProposalPlace(proposal, true, false, visit,
			attractionReference.apply(visit.attractionId()))));
		return proposal;
	}

	public void apply(LocalDateTime time, long revision, String warning) {
		if (status != Status.PENDING_APPROVAL) {
			throw new IllegalStateException("대기 중인 일정 제안만 반영할 수 있습니다.");
		}
		appliedAt = time;
		appliedRevision = revision;
		operatingInfoWarning = warning;
		status = Status.APPLIED;
	}

	public enum Status {
		PENDING_APPROVAL, APPLIED
	}
}
