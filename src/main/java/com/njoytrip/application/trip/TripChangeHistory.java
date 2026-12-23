package com.njoytrip.application.trip;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.trip.required.TripProposalRepository;
import com.njoytrip.domain.trip.TripProposalPlace;
import com.njoytrip.domain.trip.TripProposalPlace.Visit;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TripChangeHistory {

	private final TripProposalRepository proposals;

	@Transactional(readOnly = true)
	public List<AppliedChange> find(long tripId, long memberId) {
		return proposals.findAppliedWithPlaces(tripId, memberId).stream()
			.map(proposal -> changes(proposal.getAppliedAt(), proposal.getPlaces()))
			.filter(change -> !change.visits().isEmpty())
			.toList();
	}

	private static AppliedChange changes(LocalDateTime appliedAt, List<TripProposalPlace> places) {
		Map<Long, Visit> before = new HashMap<>();
		Set<Long> retained = new HashSet<>();
		var changes = new ArrayList<VisitChange>();
		for (var place : places) {
			if (!place.isProposed()) {
				before.put(place.getVisit().sourcePlaceId(), place.getVisit());
			}
		}
		for (var place : places) {
			if (!place.isProposed()) {
				continue;
			}
			var after = place.getVisit();
			var source = before.get(after.sourcePlaceId());
			if (source != null) {
				retained.add(after.sourcePlaceId());
			}
			if (source == null || !Objects.equals(source.visitDate(), after.visitDate()) || source.visitOrder() != after.visitOrder()) {
				changes.add(new VisitChange(source, after));
			}
		}
		for (var place : places) {
			if (!place.isProposed() && !retained.contains(place.getVisit().sourcePlaceId())) {
				changes.add(new VisitChange(place.getVisit(), null));
			}
		}
		return new AppliedChange(appliedAt, List.copyOf(changes));
	}

	public record AppliedChange(LocalDateTime appliedAt, List<VisitChange> visits) {}

	public record VisitChange(Visit before, Visit after) {
		public Visit visit() {
			return before == null ? after : before;
		}
	}
}
