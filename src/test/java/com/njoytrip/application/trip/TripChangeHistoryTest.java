package com.njoytrip.application.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.trip.required.TripProposalRepository;
import com.njoytrip.domain.trip.Trip;
import com.njoytrip.domain.trip.TripProposal;
import com.njoytrip.domain.trip.TripProposalPlace.Visit;

class TripChangeHistoryTest {

	@Test
	void returnsActualChangesAndSkipsApprovedPreviewSnapshotsWithNoChanges() {
		var repo = mock(TripProposalRepository.class);
		var date = LocalDate.of(2026, 12, 23);
		var trip = Trip.create(9L, "여행", date, date.plusDays(1));
		var before = new Visit(1L, 10, "시장", date, null, null, 1, null, null);
		var removed = new Visit(2L, 20, "공원", date, null, null, 2, null, null);
		var reordered = new Visit(1L, 10, "시장", date, null, null, 2, null, null);
		var added = new Visit(null, 30, "전시관", date, null, null, 1, null, null);
		var applied = TripProposal.create(trip, List.of(before, removed), List.of(added, reordered), id -> null);
		var noChange = TripProposal.create(trip, List.of(before), List.of(before), id -> null);
		applied.apply(date.atStartOfDay(), 1, null);
		noChange.apply(date.plusDays(1).atStartOfDay(), 2, null);
		given(repo.findAppliedWithPlaces(7, 9)).willReturn(List.of(noChange, applied));

		assertThat(new TripChangeHistory(repo).find(7, 9)).singleElement().satisfies(change -> {
			assertThat(change.visits()).extracting(TripChangeHistory.VisitChange::before)
				.containsExactly(null, before, removed);
			assertThat(change.visits()).extracting(TripChangeHistory.VisitChange::after)
				.containsExactly(added, reordered, null);
		});
	}
}
