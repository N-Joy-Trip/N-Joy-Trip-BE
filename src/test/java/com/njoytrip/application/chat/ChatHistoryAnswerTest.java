package com.njoytrip.application.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.application.trip.TripChangeHistory;
import com.njoytrip.application.trip.TripChangeHistory.AppliedChange;
import com.njoytrip.application.trip.TripChangeHistory.VisitChange;
import com.njoytrip.domain.chat.ChatReplyReference;
import com.njoytrip.domain.chat.ChatReplyReference.Place;
import com.njoytrip.domain.chat.ChatReplyReference.Scope;
import com.njoytrip.domain.trip.TripProposalPlace.Visit;

class ChatHistoryAnswerTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 23);
	private final ChatMessageWorkRepository messages = mock(ChatMessageWorkRepository.class);
	private final TripChangeHistory history = mock(TripChangeHistory.class);
	private final ChatHistoryAnswer answer = new ChatHistoryAnswer(messages, history);

	@Test
	void distinguishesAddsDeletesAndOrderChangesInAnApprovedProposal() {
		given(messages.findRoomOwner(1, 7)).willReturn(Optional.of(9L));
		given(history.find(7, 9)).willReturn(List.of(new AppliedChange(null, List.of(
			new VisitChange(null, visit(null, "공원", DAY, 1)),
			new VisitChange(visit(2L, "시장", null, 1), null),
			new VisitChange(visit(3L, "카페", DAY, 1), visit(3L, "카페", DAY, 2))))));

		assertThat(answer.answer(context(null), historyQuestion(null)))
			.contains("공원 추가", "시장 삭제 · 기존 날짜 미지정", "카페 순서 변경", "1번째 → 2026-12-23 2번째");
		assertThat(answer.answer(context(null), historyQuestion("없는 장소"))).contains("변경 이력을 찾지 못했어요");
	}

	@Test
	void resolvesAnExplicitReferenceToThePreviousVisitAndChecksOwnershipFirst() {
		assertThat(answer.answer(context(null), historyQuestion("카페"))).contains("확인하지 못했어요");
		then(history).shouldHaveNoInteractions();

		given(messages.findRoomOwner(1, 7)).willReturn(Optional.of(9L));
		assertThat(answer.answer(context(null), historyQuestion("이거"))).contains("어느 방문");
		var previous = new ChatContext.PreviousReply(2, new ChatReplyReference(1, Scope.VISIT,
			List.of(new Place(3L, 8, 1, 2, "카페"))));
		given(history.find(7, 9)).willReturn(List.of(new AppliedChange(DAY.atStartOfDay(), List.of(
			new VisitChange(visit(4L, "카페", DAY, 1), null),
			new VisitChange(visit(3L, "카페", DAY, 2), visit(3L, "카페", DAY.plusDays(1), 1))))));

		assertThat(answer.answer(context(previous), historyQuestion("이거")))
			.contains("2026-12-23 2번째 → 2026-12-24 1번째").doesNotContain("삭제");
	}

	private static Visit visit(Long id, String name, LocalDate date, int order) {
		return new Visit(id, 8, name, date, null, null, order, null, null);
	}

	private static ChatContext context(ChatContext.PreviousReply previous) {
		return new ChatContext(1, 1, "변경 이력 확인", List.of(), null,
			new TripContext(7, "여행", DAY, DAY.plusDays(1), List.of()), previous);
	}

	private static InterpretedQuestion historyQuestion(String name) {
		return new InterpretedQuestion(ChatIntent.CHANGE_HISTORY, name, null, null, null, false,
			List.of(), List.of(), false, null);
	}
}
