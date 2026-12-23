package com.njoytrip.application.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.chat.provider.ChatContextFinder;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.ChatRoom;
import com.njoytrip.domain.trip.Trip;
import com.njoytrip.domain.trip.TripPlace;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
class ChatContextServiceTest {

	@Autowired ChatContextFinder contexts;
	@Autowired EntityManager em;

	@Test
	void firstQuestionOnUndatedEmptyTrip() {
		var room = room("새 여행", null);
		var question = message(room, " 어디로 갈까? ");
		var context = load(question);

		assertThat(context.messageId()).isEqualTo(question.getId());
		assertThat(context.roomId()).isEqualTo(room.getId());
		assertThat(context.question()).isEqualTo("어디로 갈까?");
		assertThat(context.history()).isEmpty();
		assertThat(context.summary()).isNull();
		assertThat(context.trip().startDate()).isNull();
		assertThat(context.trip().endDate()).isNull();
		assertThat(context.trip().visits()).isEmpty();
	}

	@Test
	void onlyLastTenEarlierCompletedTurnsOfThisRoomInChronologicalOrder() {
		var room = room("서울", null);
		var other = room("부산", null);
		for (int i = 1; i <= 11; i++) {
			complete(message(room, "질문" + i));
		}
		message(room, "미완료");
		complete(message(other, "다른 여행"));
		var question = message(room, "비 오면?");
		complete(message(room, "이후 질문"));

		var history = load(question).history();
		assertThat(history).extracting(ChatContext.ConversationTurn::question)
			.containsExactly("질문2", "질문3", "질문4", "질문5", "질문6",
				"질문7", "질문8", "질문9", "질문10", "질문11");
		assertThat(history.getLast().answer()).isEqualTo("질문11 답변");
	}

	@Test
	void readsLatestTripAndKeepsRepeatVisitsInDateAndVisitOrderWithUndatedLast() {
		var first = LocalDate.of(2026, 7, 1);
		var second = first.plusDays(1);
		var room = room("이전 제목", first);
		var trip = room.getTrip();
		var question = message(room, "둘째 날 일정은?");
		trip.update("속초 여행", first, second);
		var museum = attraction("박물관");
		var beach = attraction("해변");
		var pending = visit(trip, museum, null, 1);
		var repeat = visit(trip, museum, second, 1);
		var afternoon = visit(trip, beach, first, 2);
		var morning = visit(trip, museum, first, 1);
		visit(room("다른 여행", first).getTrip(), beach, first, 1);

		var schedule = load(question).trip();
		assertThat(schedule.planId()).isEqualTo(trip.getId());
		assertThat(schedule.title()).isEqualTo("속초 여행");
		assertThat(schedule.startDate()).isEqualTo(first);
		assertThat(schedule.endDate()).isEqualTo(second);
		assertThat(schedule.visits()).containsExactly(
			new TripContext.Visit(morning.getId(), museum.getId(), "박물관", first, 1),
			new TripContext.Visit(afternoon.getId(), beach.getId(), "해변", first, 2),
			new TripContext.Visit(repeat.getId(), museum.getId(), "박물관", second, 1),
			new TripContext.Visit(pending.getId(), museum.getId(), "박물관", null, 1));
	}

	@Test
	void rejectsRoomWithMismatchedTravelOwner() {
		var room = room("서울", null);
		var question = message(room, "여행 일정");
		em.createQuery("update Trip t set t.memberId = 8L where t.id = :id")
			.setParameter("id", room.getTrip().getId()).executeUpdate();

		var error = assertThrows(BusinessException.class, () -> load(question));
		assertThat(error.getErrorCode()).isEqualTo(ChatErrorCode.MESSAGE_NOT_FOUND);
	}

	private ChatContext load(ChatMessage question) {
		em.flush();
		em.clear();
		return contexts.findContext(question.getId());
	}

	private ChatRoom room(String title, LocalDate start) {
		var trip = Trip.create(7L, title, start, start == null ? null : start.plusDays(1));
		em.persist(trip);
		var room = ChatRoom.create(trip);
		em.persist(room);
		return room;
	}

	private ChatMessage message(ChatRoom room, String question) {
		var message = ChatMessage.create(room, question);
		em.persist(message);
		return message;
	}

	private void complete(ChatMessage message) {
		em.createQuery("update ChatMessage m set m.status = COMPLETED, m.answer = :answer where m.id = :id")
			.setParameter("answer", message.getQuestion() + " 답변").setParameter("id", message.getId()).executeUpdate();
	}

	private Attraction attraction(String name) {
		var attraction = Attraction.create(null, name, null, null, AttractionType.TOURIST_SPOT,
			new Coordinate(37.5, 127.0), "속초", new OperatingInfo(null, null, null, null));
		em.persist(attraction);
		return attraction;
	}

	private TripPlace visit(Trip trip, Attraction attraction, LocalDate date, int order) {
		var place = TripPlace.create(trip, attraction, order);
		place.move(date, order);
		em.persist(place);
		return place;
	}
}
