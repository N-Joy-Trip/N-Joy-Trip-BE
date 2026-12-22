package com.njoytrip.application.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.provider.AttractionVisitValidator;
import com.njoytrip.application.chat.required.ChatQuestionInterpreter;
import com.njoytrip.application.chat.required.TripProposalGenerator;
import com.njoytrip.application.chat.required.TripProposalGenerator.SuggestedVisit;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.VisitAvailability;

class ChatTripProposalTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 22);
	private final ChatQuestionInterpreter interpreter = mock(ChatQuestionInterpreter.class);
	private final AttractionCandidateFinder candidates = mock(AttractionCandidateFinder.class);
	private final AttractionVisitValidator availability = mock(AttractionVisitValidator.class);
	private final TripProposalGenerator generator = mock(TripProposalGenerator.class);
	private final ChatTripProposal proposals = new ChatTripProposal(interpreter, candidates, availability, generator);
	private final ChatContext context = new ChatContext(1, 1, "박물관도 추가해줘", List.of(), null,
		new TripContext(1, "서울", DAY, DAY.plusDays(1),
			List.of(new TripContext.Visit(20, 2, "궁", DAY, 1, "예약 확인")), 7));

	@BeforeEach
	void setUp() {
		var attraction = mock(Attraction.class);
		given(attraction.getId()).willReturn(1L);
		given(attraction.getName()).willReturn("박물관");
		given(candidates.findCandidates(any())).willReturn(List.of(attraction));
		given(interpreter.interpret(context)).willReturn(new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY,
			"박물관", null, null, null, false, List.of(), List.of(), false, null));
		given(availability.validate(eq(1L), any(), any(), any())).willReturn(VisitAvailability.AVAILABLE);
	}

	@Test
	void preservesExistingVisitIdentityAndMemoInBothSnapshots() {
		suggest(new SuggestedVisit(20L, 2, DAY, null, null, 1, "기존 일정 유지", false),
			visit(1, DAY, 9, 10, 2, false));

		var draft = proposals.propose(context).orElseThrow().draft();

		assertThat(draft.before().getFirst().memo()).isEqualTo("예약 확인");
		assertThat(draft.after().getFirst().sourcePlaceId()).isEqualTo(20L);
		assertThat(draft.after().getFirst().memo()).isEqualTo("예약 확인");
		assertThat(draft.after().getLast().name()).isEqualTo("박물관");
	}

	@Test
	void rejectsOutsideCandidateOrTrip() {
		suggest(visit(99, DAY, 9, 10, 1, false));
		assertThat(proposals.propose(context).orElseThrow().draft()).isNull();
		suggest(visit(1, DAY.minusDays(1), 9, 10, 1, false));
		assertThat(proposals.propose(context).orElseThrow().draft()).isNull();
	}

	@Test
	void acceptsOnlyExplicitRevisitWithoutTimeOrOrderCollision() {
		var first = visit(1, DAY, 9, 10, 1, false);
		suggest(first, visit(1, DAY, 10, 11, 2, false));
		assertThat(proposals.propose(context).orElseThrow().draft()).isNull();
		suggest(first, visit(1, DAY, 9, 11, 2, true));
		assertThat(proposals.propose(context).orElseThrow().draft()).isNull();
		suggest(first, visit(1, DAY, 10, 11, 1, true));
		assertThat(proposals.propose(context).orElseThrow().draft()).isNull();
		suggest(first, visit(1, DAY, 10, 11, 2, true));
		assertThat(proposals.propose(context).orElseThrow().draft().after()).hasSize(2);
	}

	@Test
	void doesNotSaveTimesThatAreUnknownOrClosed() {
		suggest(visit(1, DAY, 9, 10, 1, false));
		given(availability.validate(eq(1L), any(), any(), any())).willReturn(VisitAvailability.NEEDS_CONFIRMATION);
		var unknown = proposals.propose(context).orElseThrow();
		assertThat(unknown.draft()).isNull();
		assertThat(unknown.message()).contains("운영정보");
		given(availability.validate(eq(1L), any(), any(), any())).willReturn(VisitAvailability.CLOSED_DAY);
		assertThat(proposals.propose(context).orElseThrow().draft()).isNull();
	}

	private void suggest(SuggestedVisit... visits) {
		given(generator.generate(eq(context), any(), any())).willReturn(List.of(visits));
	}

	private SuggestedVisit visit(long attractionId, LocalDate date, int start, int end, int order, boolean revisit) {
		return new SuggestedVisit(null, attractionId, date, LocalTime.of(start, 0), LocalTime.of(end, 0), order,
			"여행 동선에 가까움", revisit);
	}
}
