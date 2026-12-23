package com.njoytrip.application.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.chat.TripContext.Visit;
import com.njoytrip.application.chat.ChatContext.PreviousReply;
import com.njoytrip.application.chat.InterpretedQuestion.LookupScope;

class ChatItineraryAnswerTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 23);
	private static final TripContext TRIP = new TripContext(1, "대구 여행", DAY, DAY.plusDays(1), List.of(
		new Visit(5, 5, "공원", null, 1),
		new Visit(3, 3, "전망대", DAY.plusDays(1), 1, "노을 사진 남기기"),
		new Visit(2, 2, "백련사", DAY, 2, ""),
		new Visit(1, 1, "대구 대표 도시숲", DAY, 1, "커피 사서 산책\n벤치에서 쉬기")));

	@Test
	void groupsTheFullItineraryByDateAndKeepsItsMemosOutOfTheConversationContext() {
		var answer = resolve(TRIP, ChatIntent.ITINERARY_INFO, null, null, null);

		assertThat(answer.text()).containsSubsequence(
			"대구 여행", "2026-12-23 ~ 2026-12-24", "Day 1 (2026-12-23)",
			"1. 대구 대표 도시숲", "커피 사서 산책\n벤치에서 쉬기", "2. 백련사", "빈 메모",
			"Day 2 (2026-12-24)", "1. 전망대", "노을 사진 남기기", "날짜 미지정", "1. 공원", "저장된 메모 없음");
		assertThat(answer.contextText()).contains("대구 대표 도시숲", "백련사", "전망대")
			.doesNotContain("커피", "벤치", "노을 사진");
	}

	@Test
	void findsWhereAnActivityWasPlannedUsingTheSavedMemo() {
		var answer = resolve(TRIP, ChatIntent.ITINERARY_INFO, "벤치", 1, null);

		assertThat(answer.text()).contains("대구 대표 도시숲", "벤치에서 쉬기").doesNotContain("백련사");
		assertThat(answer.contextText()).doesNotContain("벤치");
	}

	@Test
	void asksForAnAnchorOrExplainsTheEndOfTheItineraryInsteadOfGuessing() {
		assertThat(resolve(TRIP, ChatIntent.NEXT_VISIT, null, null, null).text()).contains("방금 방문한 장소");
		assertThat(resolve(TRIP, ChatIntent.NEXT_VISIT, null, null, 1).text()).contains("몇 일차");
		assertThat(resolve(TRIP, ChatIntent.NEXT_VISIT, "공원", null, null).text()).contains("방문 날짜가 정해지지");
		assertThat(resolve(TRIP, ChatIntent.NEXT_VISIT, "전망대", 2, null).text()).contains("이후에 저장된 방문은 없어요");
		assertThat(resolve(TRIP, ChatIntent.NEXT_VISIT, null, 1, 1).text()).contains("2번째 백련사", "빈 메모");
	}

	@Test
	void reportsAnEmptyDay() {
		var empty = new TripContext(1, "대구 여행", DAY, DAY.plusDays(1), List.of());

		assertThat(resolve(empty, ChatIntent.ITINERARY_INFO, null, 1, null).text()).contains("Day 1", "저장된 방문 장소가 없어요");
	}

	@Test
	void resolvesADayLookupAndThenUsesTheDisplayedVisitIdForAnOrdinalFollowUp() {
		var firstQuestion = new InterpretedQuestion(ChatIntent.VISIT_MEMO, "할 일", null, null, null, false,
			List.of(), List.of(), true, "어떤 장소를 확인할까요?", null, List.of(), null, null, LookupScope.DAY);
		var first = ChatItineraryAnswer.resolve(new ChatContext(1, 1, "우리 첫날에 뭐 하기로 했더라?", List.of(), null, TRIP), firstQuestion);

		assertThat(first.reference().day()).isEqualTo(1);
		assertThat(first.reference().places()).extracting(place -> place.visitId()).containsExactly(1L, 2L);
		assertThat(first.text()).contains("커피 사서 산책", "백련사");

		var updated = new TripContext(1, "대구 여행", DAY, DAY.plusDays(1), List.of(
			new Visit(2, 2, "백련사", DAY, 1, "메모가 갱신됨"),
			new Visit(1, 1, "대구 대표 도시숲", DAY, 2, "다른 메모")));
		var followUp = new ChatContext(2, 1, "2번째 방문지의 메모만 보여줘", List.of(), null, updated,
			new PreviousReply(1, first.reference()));
		var secondQuestion = new InterpretedQuestion(ChatIntent.VISIT_MEMO, null, null, null, null, false,
			List.of(), List.of(), false, null, null, List.of(), null, 2, LookupScope.VISIT);

		var second = ChatItineraryAnswer.resolve(followUp, secondQuestion);

		assertThat(second.text()).isEqualTo("메모가 갱신됨");
		assertThat(second.reference().places().getFirst().visitId()).isEqualTo(2L);
	}

	@Test
	void anExplicitOrdinalLooksUpTheVisitEvenIfTheInterpreterReturnsNextVisit() {
		var question = new InterpretedQuestion(ChatIntent.NEXT_VISIT, "전망대", null, null, 2, false,
			List.of(), List.of(), false, null);
		var lookup = new ChatContext(3, 1, "day2의 첫번째 방문이어디야", List.of(), null, TRIP);
		var relative = new ChatContext(4, 1, "day2의 첫번째 방문 다음은?", List.of(), null, TRIP);

		var answer = ChatItineraryAnswer.resolve(lookup, question);

		assertThat(answer.text()).contains("Day2 1번째 전망대").doesNotContain("이후에 저장된 방문은 없어요");
		assertThat(answer.reference().places().getFirst().visitId()).isEqualTo(3L);
		assertThat(ChatItineraryAnswer.resolve(relative, question).text()).contains("이후에 저장된 방문은 없어요");
	}

	@Test
	void explainsThatTheRequestedDayHasNoVisitsWhenLookingUpItsFirstStop() {
		var trip = new TripContext(7, "대구", DAY, DAY.plusDays(2), TRIP.visits());
		var context = new ChatContext(8, 1, "day3 첫번째 방문이 어디야?", List.of(), null, trip);
		var question = new InterpretedQuestion(ChatIntent.ITINERARY_INFO, null, null, null, 3, false,
			List.of(), List.of(), false, null, null, List.of(), null, 1, LookupScope.DAY);

		assertThat(ChatItineraryAnswer.resolve(context, question).text())
			.isEqualTo("Day 3 (2026-12-25)에 저장된 방문 장소가 없어요.");
	}

	private static ChatItineraryAnswer resolve(TripContext trip, ChatIntent intent, String query, Integer day, Integer order) {
		var context = new ChatContext(1, 1, "일정을 확인해줘", List.of(), null, trip);
		var question = new InterpretedQuestion(intent, query, null, null, day, false,
			List.of(), List.of(), false, null, null, List.of(), null, order);
		return ChatItineraryAnswer.resolve(context, question);
	}
}
