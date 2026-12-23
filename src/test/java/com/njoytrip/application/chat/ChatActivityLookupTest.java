package com.njoytrip.application.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.chat.InterpretedQuestion.LookupScope;
import com.njoytrip.application.chat.TripContext.Visit;

class ChatActivityLookupTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 23);
	private static final TripContext TRIP = new TripContext(1, "여행", DAY, DAY.plusDays(1), List.of(
		new Visit(1, 1, "첫 장소", DAY, 1, "아메리카노 마시기"),
		new Visit(2, 2, "둘째 장소", DAY.plusDays(1), 1, "아메리카노 주문"),
		new Visit(3, 3, "날짜 미지정 카페", null, 1, "아메리카노 비교"),
		new Visit(4, 4, "메모 없음", DAY, 2),
		new Visit(5, 5, "빈 메모", DAY, 3, "")));

	@Test
	void usesAnExplicitDayAndReturnsAllMatchesWhenNoDayIsSpecified() {
		var one = ChatActivityLookup.answer(context("Day2 어디에서 마시기로 했지?", TRIP), activity("아메리카노")).orElseThrow();
		assertThat(one.text()).contains("둘째 장소").doesNotContain("첫 장소", "날짜 미지정 카페");
		assertThat(one.reference().day()).isEqualTo(2);

		var several = ChatActivityLookup.answer(context("언제 마시기로 했더라?", TRIP), activity("아메리카노")).orElseThrow();
		assertThat(several.text()).contains("여러 곳", "첫 장소", "둘째 장소", "날짜 미지정 카페");
		assertThat(several.contextText()).doesNotContain("아메리카노");
	}

	@Test
	void distinguishesMissingActivityFromInvalidDayAndFallsBackToRelatedWords() {
		assertThat(ChatActivityLookup.answer(context("Day3 커피 언제?", TRIP), activity("커피")).orElseThrow().text())
			.contains("여행 기간");
		var undated = new TripContext(1, "여행", null, null, List.of());
		assertThat(ChatActivityLookup.answer(context("Day1 커피 언제?", undated), activity("커피")).orElseThrow().text())
			.contains("여행 기간");
		assertThat(ChatActivityLookup.answer(context("초콜릿 언제?", TRIP), activity("초콜릿")).orElseThrow().text())
			.contains("찾지 못했어요");
		assertThat(ChatActivityLookup.answer(context("Day1 커피 언제?", TRIP), activity("아메리카노를 마시기"))
			.orElseThrow().text()).contains("첫 장소");
		assertThat(ChatActivityLookup.answer(context("아메리카노 언제?", TRIP), activity(" ")).orElseThrow().text())
			.contains("여러 곳");
	}

	private static ChatContext context(String question, TripContext trip) {
		return new ChatContext(1, 1, question, List.of(), null, trip);
	}

	private static InterpretedQuestion activity(String term) {
		return new InterpretedQuestion(ChatIntent.ITINERARY_INFO, term, null, null, null, false,
			List.of(), List.of(), false, null, null, List.of(), null, null, LookupScope.ACTIVITY);
	}
}
