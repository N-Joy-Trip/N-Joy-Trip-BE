package com.njoytrip.application.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
import com.njoytrip.application.attraction.provider.AttractionVisitValidator;
import com.njoytrip.application.chat.required.TripProposalGenerator;
import com.njoytrip.application.chat.required.TripProposalGenerator.SuggestedVisit;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.VisitAvailability;

class ChatTripProposalTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 22);
	private final AttractionCandidateFinder candidates = mock(AttractionCandidateFinder.class);
	private final AttractionVisitValidator availability = mock(AttractionVisitValidator.class);
	private final TripProposalGenerator generator = mock(TripProposalGenerator.class);
	private final ChatTripProposal proposals = new ChatTripProposal(candidates, availability, generator);
	private final ChatContext context = new ChatContext(1, 1, "박물관도 추가해줘", List.of(), null,
		new TripContext(1, "서울", DAY, DAY.plusDays(1),
			List.of(new TripContext.Visit(20, 2, "궁", DAY, 1, "예약 확인")), 7));

	private final InterpretedQuestion question = new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY,
		"박물관", null, null, null, false, List.of(), List.of(), false, null);

	@BeforeEach
	void setUp() {
		var attraction = mock(Attraction.class);
		given(attraction.getId()).willReturn(1L);
		given(attraction.getName()).willReturn("박물관");
		given(candidates.findCandidates(any())).willReturn(List.of(attraction));
		given(availability.validate(eq(1L), any(), any(), any())).willReturn(VisitAvailability.AVAILABLE);
	}

	@Test
	void preservesExistingVisitIdentityAndMemoInBothSnapshots() {
		suggest(new SuggestedVisit(20L, 2, DAY, null, null, 1, "기존 일정 유지", false),
			visit(1, DAY, 9, 10, 2, false));

		var draft = proposals.propose(context, question).orElseThrow().draft();

		assertThat(draft.before().getFirst().memo()).isEqualTo("예약 확인");
		assertThat(draft.after().getFirst().sourcePlaceId()).isEqualTo(20L);
		assertThat(draft.after().getFirst().memo()).isEqualTo("예약 확인");
		assertThat(draft.after().getLast().name()).isEqualTo("박물관");
	}

	@Test
	void rejectsOutsideCandidateOrTrip() {
		suggest(visit(99, DAY, 9, 10, 1, false));
		assertThat(proposals.propose(context, question).orElseThrow().draft()).isNull();
		suggest(visit(1, DAY.minusDays(1), 9, 10, 1, false));
		assertThat(proposals.propose(context, question).orElseThrow().draft()).isNull();
	}

	@Test
	void acceptsOnlyExplicitRevisitWithoutTimeOrOrderCollision() {
		var first = visit(1, DAY, 9, 10, 1, false);
		suggest(first, visit(1, DAY, 10, 11, 2, false));
		assertThat(proposals.propose(context, question).orElseThrow().draft()).isNull();
		suggest(first, visit(1, DAY, 9, 11, 2, true));
		assertThat(proposals.propose(context, question).orElseThrow().draft()).isNull();
		suggest(first, visit(1, DAY, 10, 11, 1, true));
		assertThat(proposals.propose(context, question).orElseThrow().draft()).isNull();
		suggest(first, visit(1, DAY, 10, 11, 2, true));
		assertThat(proposals.propose(context, question).orElseThrow().draft().after()).hasSize(2);
	}

	@Test
	void doesNotSaveTimesThatAreUnknownOrClosed() {
		suggest(visit(1, DAY, 9, 10, 1, false));
		given(availability.validate(eq(1L), any(), any(), any())).willReturn(VisitAvailability.NEEDS_CONFIRMATION);
		var unknown = proposals.propose(context, question).orElseThrow();
		assertThat(unknown.draft()).isNull();
		assertThat(unknown.message()).contains("운영정보");
		given(availability.validate(eq(1L), any(), any(), any())).willReturn(VisitAvailability.CLOSED_DAY);
		assertThat(proposals.propose(context, question).orElseThrow().draft()).isNull();
	}

	@Test
	void allowsAnExistingVisitToMoveToAnotherDateWithUnconfirmedHours() {
		var nextDay = DAY.plusDays(1);
		suggest(new SuggestedVisit(20L, 2, nextDay, LocalTime.of(10, 0), LocalTime.of(11, 0), 1,
			"둘째 날로 이동", false));
		given(availability.validate(eq(2L), eq(nextDay), any(), any())).willReturn(VisitAvailability.NEEDS_CONFIRMATION);

		var result = proposals.propose(context, question).orElseThrow();
		assertThat(result.draft().after()).singleElement().satisfies(visit -> {
			assertThat(visit.visitDate()).isEqualTo(nextDay);
			assertThat(visit.sourcePlaceId()).isEqualTo(20L);
			assertThat(visit.memo()).isEqualTo("예약 확인");
		});

		given(availability.validate(eq(2L), eq(nextDay), any(), any())).willReturn(VisitAvailability.CLOSED_DAY);
		assertThat(proposals.propose(context, question).orElseThrow().draft()).isNull();
	}

	@Test
	void acceptsDateOnlyMoveAndLeavesTheOtherReorderedVisitUntimed() {
		var nextDay = DAY.plusDays(1);
		var trip = new TripContext(1, "서울", DAY, nextDay, List.of(
			new TripContext.Visit(20, 2, "도서관", DAY, 1),
			new TripContext.Visit(21, 3, "공원", nextDay, 1)), 7);
		var dateOnly = new ChatContext(1, 1, "도서관을 둘째 날로 옮겨줘", List.of(), null, trip);
		given(generator.generate(eq(dateOnly), eq(question), any())).willReturn(List.of(
			new SuggestedVisit(20L, 2, nextDay, null, null, 1, "둘째 날로 이동", false),
			new SuggestedVisit(21L, 3, nextDay, null, null, 2, "기존 일정 유지", false)));
		given(availability.validateDay(2L, nextDay)).willReturn(VisitAvailability.NEEDS_CONFIRMATION);

		var visits = proposals.propose(dateOnly, question).orElseThrow().draft().after();
		assertThat(visits).extracting(visit -> visit.sourcePlaceId()).containsExactly(20L, 21L);
		assertThat(visits).allSatisfy(visit -> {
			assertThat(visit.startTime()).isNull();
			assertThat(visit.endTime()).isNull();
		});
		then(availability).should().validateDay(2L, nextDay);
		then(availability).shouldHaveNoMoreInteractions();
	}

	@Test
	void retriesWithAnAlternativeWhenASelectedPlaceHasUnknownHours() {
		var first = place(1L, "카페 접속");
		var alternative = place(4L, "다른 카페");
		given(candidates.findCandidates(any())).willReturn(List.of(first, alternative));
		given(availability.validate(eq(1L), any(), any(), any())).willReturn(VisitAvailability.NEEDS_CONFIRMATION);
		given(availability.validate(eq(4L), any(), any(), any())).willReturn(VisitAvailability.AVAILABLE);
		given(generator.generate(context, question, List.of(first, alternative)))
			.willReturn(List.of(visit(1, DAY, 9, 10, 1, false)));
		given(generator.generate(context, question, List.of(alternative)))
			.willReturn(List.of(visit(4, DAY, 9, 10, 1, false)));

		assertThat(proposals.propose(context, question).orElseThrow().draft().after())
			.extracting(item -> item.name()).containsExactly("다른 카페");
	}

	@Test
	void offersRemainingCandidatesWhenTheRetryCannotBuildADraft() {
		var first = place(1L, "카페 접속");
		var second = place(2L, "휴무 카페");
		var remaining = place(3L, "다른 카페");
		given(candidates.findCandidates(any())).willReturn(List.of(first, second, remaining));
		given(availability.validate(eq(1L), any(), any(), any())).willReturn(VisitAvailability.NEEDS_CONFIRMATION);
		given(availability.validate(eq(2L), any(), any(), any())).willReturn(VisitAvailability.CLOSED_DAY);
		given(generator.generate(context, question, List.of(first, second, remaining)))
			.willReturn(List.of(visit(1, DAY, 9, 10, 1, false)));
		given(generator.generate(context, question, List.of(second, remaining)))
			.willReturn(List.of(visit(2, DAY, 9, 10, 1, false)));

		var result = proposals.propose(context, question).orElseThrow();
		assertThat(result.draft()).isNull();
		assertThat(result.message()).contains("다른 카페", "일정에는 반영하지 않았어요").doesNotContain("휴무 카페");
	}

	@Test
	void asksInsteadOfReplacingAPlaceTheUserSpecified() {
		var named = new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, "카페", "경주", null, null, false,
			List.of(), List.of(), false, null, Ranking.PLACE_NAME, List.of("카페 접속"));
		var first = place(1L, "카페 접속");
		var alternative = place(4L, "다른 카페");
		given(candidates.findCandidates(new Criteria("카페 접속", "경주", null, 6, false, Ranking.PLACE_NAME)))
			.willReturn(List.of(first));
		given(candidates.findCandidates(named.toCriteria(15).orElseThrow())).willReturn(List.of(alternative));
		given(availability.validate(eq(1L), any(), any(), any())).willReturn(VisitAvailability.NEEDS_CONFIRMATION);
		given(generator.generate(context, named, List.of(first, alternative)))
			.willReturn(List.of(visit(1, DAY, 9, 10, 1, false)));

		var result = proposals.propose(context, named).orElseThrow();
		assertThat(result.draft()).isNull();
		assertThat(result.message()).contains("카페 접속", "바꿀까요?").doesNotContain("다른 카페");
		then(generator).should().generate(context, named, List.of(first, alternative));
		then(generator).shouldHaveNoMoreInteractions();
	}

	@Test
	void resolvesEachPreviouslyRecommendedPlaceAndProducesAnApprovableDraft() {
		var exact = namedQuestion();
		var station = place(21L, "동방역");
		var park = place(22L, "물너울공원");
		var other = place(23L, "동방역 카페");
		given(candidates.findCandidates(new Criteria("동방역", "경주", null, 6, false, Ranking.PLACE_NAME)))
			.willReturn(List.of(other, station));
		given(candidates.findCandidates(new Criteria("물너울공원", "경주", null, 6, false, Ranking.PLACE_NAME)))
			.willReturn(List.of(park));
		given(availability.validate(eq(21L), any(), any(), any())).willReturn(VisitAvailability.AVAILABLE);
		given(availability.validate(eq(22L), any(), any(), any())).willReturn(VisitAvailability.AVAILABLE);
		var existing = new SuggestedVisit(20L, 2, DAY, null, null, 1, "기존 일정 유지", false);
		given(generator.generate(context, exact, List.of(station, park)))
			.willReturn(List.of(existing, visit(21, DAY, 10, 11, 2, false), visit(22, DAY, 11, 12, 3, false)));

		var draft = proposals.propose(context, exact).orElseThrow().draft();

		assertThat(draft.after()).extracting(visit -> visit.name()).containsExactly("궁", "동방역", "물너울공원");
		assertThat(draft.after().getFirst().sourcePlaceId()).isEqualTo(20L);
	}

	@Test
	void asksForTheExactPlaceRatherThanSubstitutingAnotherCandidate() {
		var exact = namedQuestion();
		var other = place(23L, "동방역 카페");
		given(candidates.findCandidates(new Criteria("동방역", "경주", null, 6, false, Ranking.PLACE_NAME)))
			.willReturn(List.of(other));

		var result = proposals.propose(context, exact).orElseThrow();

		assertThat(result.message()).contains("동방역").contains("정식 장소명");
		assertThat(result.draft()).isNull();
		then(generator).shouldHaveNoInteractions();
	}

	private InterpretedQuestion namedQuestion() {
		return new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, null, "경주", null, null, false,
			List.of(), List.of(), false, null, Ranking.PLACE_NAME, List.of("동방역", "물너울공원"));
	}

	private Attraction place(long id, String name) {
		var place = mock(Attraction.class);
		given(place.getId()).willReturn(id);
		given(place.getName()).willReturn(name);
		return place;
	}

	private void suggest(SuggestedVisit... visits) {
		given(generator.generate(eq(context), any(), any())).willReturn(List.of(visits));
	}

	private SuggestedVisit visit(long attractionId, LocalDate date, int start, int end, int order, boolean revisit) {
		return new SuggestedVisit(null, attractionId, date, LocalTime.of(start, 0), LocalTime.of(end, 0), order,
			"여행 동선에 가까움", revisit);
	}
}
