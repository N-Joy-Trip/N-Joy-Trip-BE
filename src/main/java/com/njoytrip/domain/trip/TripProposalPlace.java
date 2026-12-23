package com.njoytrip.domain.trip;

import java.time.LocalDate;
import java.time.LocalTime;

import com.njoytrip.domain.AbstractEntity;
import com.njoytrip.domain.attraction.Attraction;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "trip_proposal_place")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TripProposalPlace extends AbstractEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "proposal_id", nullable = false)
	private TripProposal proposal;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "attraction_ref_id")
	private Attraction attraction;

	@Column(nullable = false)
	private boolean proposed;

	@Column(nullable = false)
	private boolean removalRequested;

	@Embedded
	private Visit visit;

	TripProposalPlace(TripProposal proposal, boolean proposed, boolean removalRequested, Visit visit, Attraction attraction) {
		this.proposal = proposal;
		this.proposed = proposed;
		this.removalRequested = removalRequested;
		this.visit = visit;
		this.attraction = attraction;
	}

	// Snapshot IDs stay readable if the source visit or attraction is deleted later.
	@Embeddable
	public record Visit(Long sourcePlaceId, @Column(nullable = false) long attractionId,
		@Column(nullable = false, length = 200) String name, LocalDate visitDate,
		@Column(columnDefinition = "TIME(6)") LocalTime startTime, @Column(columnDefinition = "TIME(6)") LocalTime endTime,
		@Column(nullable = false) int visitOrder, @Column(length = 2000) String memo, @Column(length = 500) String reason) {}
}
