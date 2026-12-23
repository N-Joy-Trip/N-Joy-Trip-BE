package com.njoytrip.application.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import com.njoytrip.application.chat.provider.ChatContextFinder;
import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.provider.TripProposalFinder;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.ChatRoom;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.trip.Trip;
import com.njoytrip.domain.trip.TripPlace;
import com.njoytrip.domain.trip.TripProposalPlace.Visit;

import jakarta.persistence.EntityManager;

@SpringBootTest
class ChatProposalCompletionTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 22);

	@Autowired ChatProposalCompletion completion;
	@Autowired ChatContextFinder contexts;
	@Autowired ChatMessageWorkRepository messages;
	@Autowired TripProposalFinder proposals;
	@Autowired EntityManager entityManager;
	@Autowired TransactionTemplate transaction;
	@Autowired JdbcClient jdbc;

	@Test
	void storesPreviewAndLinksMessageWithoutChangingTrip() {
		var fixture = fixture();
		int attempt = claimDueMessage(fixture.messageId());
		var event = completion.complete(contexts.findContext(fixture.messageId()), attempt, fixture.draft(),
			"미술관을 추가하는 제안을 만들었어요.").orElseThrow();
		assertThat(event.answer()).contains("미술관을 추가하는 제안", "미리보기", "미술관은(는) 해당 날짜에 휴무예요.");

		assertThat(messages.findById(fixture.messageId()).orElseThrow().getProposalId()).isEqualTo(event.proposalId());
		var preview = proposals.find(fixture.owner(), fixture.planId(), event.proposalId());
		assertThat(preview.before()).containsExactly(fixture.before());
		assertThat(preview.after()).containsExactlyElementsOf(fixture.draft().after());
		assertThat(preview.baseRevision()).isZero();
		assertThat(jdbc.sql("select count(*) from trip_place where trip_id=?").param(fixture.planId())
			.query(Integer.class).single()).isOne();
		assertThatThrownBy(() -> proposals.find(fixture.owner() + 1, fixture.planId(), event.proposalId()))
			.isInstanceOf(BusinessException.class);
		assertThatThrownBy(() -> proposals.find(fixture.owner(), fixture.planId() + 1, event.proposalId()))
			.isInstanceOf(BusinessException.class);
		assertThat(completion.complete(contexts.findContext(fixture.messageId()), attempt, fixture.draft(), null)).isEmpty();
		assertThat(jdbc.sql("select count(*) from trip_proposal where trip_id=?").param(fixture.planId())
			.query(Integer.class).single()).isOne();
	}

	@Test
	void dropsProposalWhenTripChangesDuringGeneration() {
		var fixture = fixture();
		int attempt = claimDueMessage(fixture.messageId());
		var context = contexts.findContext(fixture.messageId());
		jdbc.sql("update trip set revision=revision+1 where id=?").param(fixture.planId()).update();

		var event = completion.complete(context, attempt, fixture.draft(), null).orElseThrow();

		assertThat(event.proposalId()).isNull();
		assertThat(event.answer()).contains("일정이 바뀌었어요");
	}

	private int claimDueMessage(long messageId) {
		jdbc.sql("update chat_message set next_dispatch_at=timestampadd(second, -1, current_timestamp) where id=?")
			.param(messageId).update();
		int attempt = messages.claim(messageId, 120, 3);
		assertThat(attempt).isOne();
		return attempt;
	}

	private Fixture fixture() {
		return transaction.execute(status -> {
			var member = MemberFixture.createMember(MemberFixture.createOAuthIdentity(UUID.randomUUID().toString()));
			entityManager.persist(member);
			long owner = member.getId();
			var trip = Trip.create(owner, "서울 여행", DAY, DAY);
			entityManager.persist(trip);
			var room = ChatRoom.create(trip);
			entityManager.persist(room);
			var message = ChatMessage.create(room, "전시도 추가해 줘");
			entityManager.persist(message);
			var attraction = attraction("박물관");
			var newAttraction = attraction("미술관");
			var place = TripPlace.create(trip, attraction, 1);
			place.move(DAY, 1);
			place.createMemo("예약 확인");
			entityManager.persist(place);
			var before = new Visit(place.getId(), attraction.getId(), "박물관", DAY, null, null, 1, "예약 확인", null);
			var after = new Visit(null, newAttraction.getId(), "미술관", DAY, LocalTime.of(11, 0),
				LocalTime.NOON, 2, null, "전시 관람");
			return new Fixture(owner, trip.getId(), message.getId(), before,
				new ChatTripProposal.Draft(List.of(before), List.of(before, after), Set.of(),
					List.of("미술관은(는) 해당 날짜에 휴무예요.")));
		});
	}

	private Attraction attraction(String name) {
		var attraction = Attraction.create(null, name, null, null, AttractionType.CULTURAL_FACILITY,
			new Coordinate(37.5, 127.0), "서울", new OperatingInfo(null, "09:00~18:00", "연중무휴", null));
		entityManager.persist(attraction);
		return attraction;
	}

	private record Fixture(long owner, long planId, long messageId, Visit before, ChatTripProposal.Draft draft) {}
}
