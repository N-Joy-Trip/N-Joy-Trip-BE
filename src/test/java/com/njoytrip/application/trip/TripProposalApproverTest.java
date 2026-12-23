package com.njoytrip.application.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.provider.TripProposalApprover;
import com.njoytrip.application.trip.provider.TripProposalFinder;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.common.DomainException;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.trip.Trip;
import com.njoytrip.domain.trip.TripPlace;
import com.njoytrip.domain.trip.TripProposal;
import com.njoytrip.domain.trip.TripProposal.Status;
import com.njoytrip.domain.trip.TripProposalPlace.Visit;

import jakarta.persistence.EntityManager;

@SpringBootTest
class TripProposalApproverTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 22);

	@Autowired TripProposalApprover approver;
	@Autowired TripProposalFinder proposals;
	@Autowired EntityManager entityManager;
	@Autowired TransactionTemplate tx;
	@Autowired JdbcClient jdbc;

	@Test
	void addsAndRemovesPlacesWhileKeepingTheOriginalIdAndLatestMemo() {
		var fixture = fixture(DAY);
		jdbc.sql("update trip_place set memo='승인 전 메모 수정' where id=?").param(fixture.keptPlaceId()).update();

		var approval = approve(fixture);
		assertThat(approval.status()).isEqualTo(Status.APPLIED);
		assertThat(approval.appliedRevision()).isEqualTo(1);
		assertThat(fixturePlaces(fixture)).hasSize(2);
		assertThat(jdbc.sql("select memo from trip_place where id=?").param(fixture.keptPlaceId())
			.query(String.class).single()).isEqualTo("승인 전 메모 수정");
		assertThat(fixturePlaces(fixture)).doesNotContain(fixture.removedPlaceId());
		assertThat(jdbc.sql("select visit_order from trip_place where trip_id=? order by visit_order").param(fixture.planId())
			.query(Integer.class).list()).containsExactly(1, 2);

		// A replay returns the original approval, even after a later itinerary edit.
		jdbc.sql("update trip set revision=revision+1 where id=?").param(fixture.planId()).update();
		assertThat(approve(fixture)).isEqualTo(approval);
		assertThat(revision(fixture)).isEqualTo(2);
	}

	@Test
	void concurrentApprovalsApplyOnlyOnce() throws Exception {
		var fixture = fixture(DAY);
		var ready = new CountDownLatch(2);
		var start = new CountDownLatch(1);
		Callable<TripProposalApprover.Approval> approve = () -> {
			ready.countDown();
			if (!start.await(5, TimeUnit.SECONDS)) {
				throw new IllegalStateException("Approval gate timed out");
			}
			return approve(fixture);
		};
		try (var threads = Executors.newFixedThreadPool(2)) {
			var first = threads.submit(approve);
			var second = threads.submit(approve);
			assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
			start.countDown();

			assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(second.get(10, TimeUnit.SECONDS));
			assertThat(fixturePlaces(fixture)).hasSize(2);
			assertThat(revision(fixture)).isEqualTo(1);
		}
	}

	@Test
	void rejectsAnotherMemberOrPlan() {
		var fixture = fixture(DAY);
		assertThatThrownBy(() -> approver.approve(0, fixture.planId(), fixture.proposalId()))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(TripErrorCode.TRIP_NOT_FOUND));
		assertThatThrownBy(() -> approver.approve(fixture.owner(), fixture.planId(), fixture.proposalId() + 1000))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(TripErrorCode.TRIP_PROPOSAL_NOT_FOUND));
		assertUnapplied(fixture, 0);
	}

	@Test
	void rejectsChangedTripRevision() {
		var fixture = fixture(DAY);
		jdbc.sql("update trip set revision=1 where id=?").param(fixture.planId()).update();
		assertThatThrownBy(() -> approve(fixture)).isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(TripErrorCode.TRIP_PROPOSAL_STALE));
		assertUnapplied(fixture, 1);
	}

	@Test
	void addsNewPlaceWithAKnownClosureWarning() {
		var fixture = fixture(DAY);
		jdbc.sql("update attraction set closed_days='매주 화요일' where id=?")
			.param(fixture.newAttractionId()).update();
		var approval = approve(fixture);
		assertThat(approval.status()).isEqualTo(Status.APPLIED);
		assertThat(approval.operatingInfoWarning()).contains("새 미술관", "휴무");
		assertThat(revision(fixture)).isEqualTo(1);
		assertThat(approve(fixture)).isEqualTo(approval);
	}

	@Test
	void movesExistingVisitWithUnknownHoursAndKeepsTheWarningForReplay() {
		var fixture = fixture(DAY, true, true);
		updateKeptPlaceHours(fixture, null, "연중무휴");

		var approved = approve(fixture);

		assertThat(approved.operatingInfoWarning()).contains("박물관", "해당 날짜에 방문 가능 여부는 확인이 필요합니다.");
		assertThat(fixturePlaces(fixture)).containsExactlyInAnyOrder(fixture.keptPlaceId(), fixture.removedPlaceId());
		assertThat(jdbc.sql("select visit_date from trip_place where id=?").param(fixture.removedPlaceId())
			.query(LocalDate.class).single()).isEqualTo(DAY);
		assertThat(jdbc.sql("select visit_date from trip_place where id=?").param(fixture.keptPlaceId())
			.query(LocalDate.class).single()).isEqualTo(DAY.plusDays(1));
		assertThat(jdbc.sql("select memo from trip_place where id=?").param(fixture.keptPlaceId())
			.query(String.class).single()).isEqualTo("예약 확인");
		assertThat(revision(fixture)).isEqualTo(1);
		assertThat(proposals.find(fixture.owner(), fixture.planId(), fixture.proposalId()).operatingInfoWarning())
			.isEqualTo(approved.operatingInfoWarning());

		updateKeptPlaceHours(fixture, "09:00~18:00", "연중무휴");
		assertThat(approve(fixture)).isEqualTo(approved);
		assertThat(revision(fixture)).isEqualTo(1);
	}

	@Test
	void rejectsAnOlderIncompleteProposalWithoutDeletingVisits() {
		var fixture = fixture(DAY, true, true, true);

		assertThatThrownBy(() -> approve(fixture)).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(TripErrorCode.TRIP_PROPOSAL_STALE));
		assertUnapplied(fixture, 0);
		assertThat(jdbc.sql("select visit_date from trip_place where id=?").param(fixture.keptPlaceId())
			.query(LocalDate.class).single()).isEqualTo(DAY);
	}

	@Test
	void movesVisitOutsideHoursWithAWarning() {
		var fixture = fixture(DAY, true, false);
		updateKeptPlaceHours(fixture, "12:00~18:00", "연중무휴");

		var approval = approve(fixture);
		assertThat(approval.status()).isEqualTo(Status.APPLIED);
		assertThat(approval.operatingInfoWarning()).contains("박물관", "운영시간을 벗어나요");
		assertThat(revision(fixture)).isEqualTo(1);
		assertThat(approve(fixture)).isEqualTo(approval);
	}

	@Test
	void movesVisitToAKnownClosureWithAWarning() {
		var fixture = fixture(DAY, true, true);
		updateKeptPlaceHours(fixture, "09:00~18:00", "매주 수요일");

		var approval = approve(fixture);
		assertThat(approval.status()).isEqualTo(Status.APPLIED);
		assertThat(approval.operatingInfoWarning()).contains("박물관", "휴무");
		assertThat(revision(fixture)).isEqualTo(1);
		assertThat(approve(fixture)).isEqualTo(approval);
	}

	@Test
	void addsDateOnlyNewPlaceWithUnknownHoursAndAWarning() {
		var fixture = fixture(DAY, false, true);
		jdbc.sql("update attraction set closed_days=null where id=?").param(fixture.newAttractionId()).update();

		var approval = approve(fixture);
		assertThat(approval.status()).isEqualTo(Status.APPLIED);
		assertThat(approval.operatingInfoWarning()).contains("새 미술관", "해당 날짜에 방문 가능 여부는 확인이 필요합니다.");
		assertThat(revision(fixture)).isEqualTo(1);
		assertThat(approve(fixture)).isEqualTo(approval);
	}

	private void updateKeptPlaceHours(Fixture fixture, String hours, String closedDays) {
		jdbc.sql("""
			update attraction set operating_hours=:hours, closed_days=:closedDays
			where id=(select attraction_id from trip_place where id=:placeId)
			""").param("hours", hours).param("closedDays", closedDays).param("placeId", fixture.keptPlaceId()).update();
	}

	@Test
	void rollsBackWhenAnInvalidStoredVisitFailsDuringApply() {
		// A malformed saved proposal inserts a new place before TripPlace.move rejects the date.
		var fixture = fixture(DAY.plusDays(1));

		assertThatThrownBy(() -> approve(fixture)).isInstanceOf(DomainException.class);
		assertUnapplied(fixture, 0);
	}

	private TripProposalApprover.Approval approve(Fixture fixture) {
		return approver.approve(fixture.owner(), fixture.planId(), fixture.proposalId());
	}

	private void assertUnapplied(Fixture fixture, long expectedRevision) {
		assertThat(proposals.find(fixture.owner(), fixture.planId(), fixture.proposalId()).status())
			.isEqualTo(Status.PENDING_APPROVAL);
		assertThat(fixturePlaces(fixture)).containsExactlyInAnyOrder(fixture.keptPlaceId(), fixture.removedPlaceId());
		assertThat(revision(fixture)).isEqualTo(expectedRevision);
	}

	private List<Long> fixturePlaces(Fixture fixture) {
		return jdbc.sql("select id from trip_place where trip_id=?").param(fixture.planId()).query(Long.class).list();
	}

	private long revision(Fixture fixture) {
		return jdbc.sql("select revision from trip where id=?").param(fixture.planId()).query(Long.class).single();
	}

	private Fixture fixture(LocalDate newVisitDate) {
		return fixture(newVisitDate, false, false);
	}

	private Fixture fixture(LocalDate newVisitDate, boolean moveKeptVisit, boolean dateOnly) {
		return fixture(newVisitDate, moveKeptVisit, dateOnly, false);
	}

	private Fixture fixture(LocalDate newVisitDate, boolean moveKeptVisit, boolean dateOnly, boolean legacyOmission) {
		return tx.execute(status -> {
			var member = MemberFixture.createMember(MemberFixture.createOAuthIdentity(UUID.randomUUID().toString()));
			entityManager.persist(member);
			var trip = Trip.create(member.getId(), "서울 여행", DAY, moveKeptVisit ? DAY.plusDays(1) : DAY);
			entityManager.persist(trip);
			var attraction = attraction("박물관");
			var oldAttraction = attraction("옛 미술관");
			var newAttraction = attraction("새 미술관");
			var keep = TripPlace.create(trip, attraction, 1);
			keep.move(DAY, 1);
			keep.createMemo("예약 확인");
			entityManager.persist(keep);
			var remove = TripPlace.create(trip, oldAttraction, 2);
			remove.move(DAY, 2);
			entityManager.persist(remove);
			var kept = new Visit(keep.getId(), attraction.getId(), "박물관", DAY, null, null, 1, "예약 확인", null);
			var removed = new Visit(remove.getId(), oldAttraction.getId(), "옛 미술관", DAY, null, null, 2, null, null);
			var added = new Visit(null, newAttraction.getId(), "새 미술관", newVisitDate, dateOnly ? null : LocalTime.of(11, 0),
				dateOnly ? null : LocalTime.NOON, 2, null, "전시 관람");
			var moved = new Visit(keep.getId(), attraction.getId(), "박물관", DAY.plusDays(1),
				dateOnly ? null : LocalTime.of(10, 0), dateOnly ? null : LocalTime.of(11, 0), 1, "예약 확인", "둘째 날로 이동");
			var other = new Visit(remove.getId(), oldAttraction.getId(), "옛 미술관", DAY, null, null, 1, null, null);
			var after = moveKeptVisit ? (legacyOmission ? List.of(moved) : List.of(other, moved)) : List.of(kept, added);
			var proposal = TripProposal.create(trip, List.of(kept, removed), after,
				moveKeptVisit ? Set.of() : Set.of(remove.getId()), id -> entityManager.getReference(Attraction.class, id));
			entityManager.persist(proposal);
			return new Fixture(member.getId(), trip.getId(), proposal.getId(), keep.getId(), remove.getId(), newAttraction.getId());
		});
	}

	private Attraction attraction(String name) {
		var attraction = Attraction.create(null, name, null, null, AttractionType.CULTURAL_FACILITY,
			new Coordinate(37.5, 127.0), "서울", new OperatingInfo(null, "09:00~18:00", "연중무휴", null));
		entityManager.persist(attraction);
		return attraction;
	}

	private record Fixture(long owner, long planId, long proposalId, long keptPlaceId, long removedPlaceId,
		long newAttractionId) {}
}
