package com.njoytrip.application.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
import com.njoytrip.application.attraction.provider.AttractionVisitValidator;
import com.njoytrip.application.chat.ChatContext.ConversationTurn;
import com.njoytrip.application.chat.InterpretedQuestion.MoveRequest;
import com.njoytrip.application.chat.required.TripProposalGenerator;
import com.njoytrip.application.chat.required.TripProposalGenerator.ResolvedMove;
import com.njoytrip.application.chat.required.TripProposalGenerator.SuggestedVisit;
import com.njoytrip.application.chat.required.TripProposalGenerator.Suggestion;
import com.njoytrip.domain.chat.ChatReplyReference;
import com.njoytrip.domain.trip.TripProposalPlace.Visit;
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
		assertThat(proposals.propose(context, question).orElseThrow().draft().after()).hasSize(3);
	}

	@Test
	void createsNewVisitWithWarningsForUnknownHoursAndKnownClosure() {
		suggest(visit(1, DAY, 9, 10, 1, false));
		given(availability.validate(eq(1L), any(), any(), any())).willReturn(VisitAvailability.NEEDS_CONFIRMATION);
		var unknown = proposals.propose(context, question).orElseThrow();
		assertThat(unknown.draft().operatingWarnings()).singleElement().asString().contains("박물관", "해당 날짜에 방문 가능 여부는 확인이 필요합니다.");
		given(availability.validate(eq(1L), any(), any(), any())).willReturn(VisitAvailability.CLOSED_DAY);
		assertThat(proposals.propose(context, question).orElseThrow().draft().operatingWarnings())
			.singleElement().asString().contains("박물관", "휴무");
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

		assertThat(result.draft().operatingWarnings()).singleElement().asString().contains("궁", "해당 날짜에 방문 가능 여부는 확인이 필요합니다.");
		given(availability.validate(eq(2L), eq(nextDay), any(), any())).willReturn(VisitAvailability.CLOSED_DAY);
		assertThat(proposals.propose(context, question).orElseThrow().draft().operatingWarnings())
			.singleElement().asString().contains("궁", "휴무");
	}

	@Test
	void acceptsDateOnlyMoveAndLeavesTheOtherReorderedVisitUntimed() {
		var nextDay = DAY.plusDays(1);
		var trip = new TripContext(1, "서울", DAY, nextDay, List.of(
			new TripContext.Visit(20, 2, "도서관", DAY, 1),
			new TripContext.Visit(21, 3, "공원", nextDay, 1)), 7);
		var dateOnly = new ChatContext(1, 1, "도서관을 둘째 날로 옮겨줘", List.of(), null, trip);
		given(generator.generate(eq(dateOnly), eq(question), any(), isNull())).willReturn(new Suggestion(List.of(
			new SuggestedVisit(20L, 2, nextDay, null, null, 1, "둘째 날로 이동", false),
			new SuggestedVisit(21L, 3, nextDay, null, null, 2, "기존 일정 유지", false)), List.of()));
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
	void preservesOtherVisitsWhenTheModelOnlyReturnsTheMovedVisit() {
		var nextDay = DAY.plusDays(1);
		var trip = new TripContext(1, "서울", DAY, nextDay, List.of(
			new TripContext.Visit(20, 2, "도서관", DAY, 1),
			new TripContext.Visit(21, 3, "공원", DAY, 2, "입구 확인"),
			new TripContext.Visit(22, 4, "식당", DAY, 3),
			new TripContext.Visit(23, 5, "박물관", nextDay, 1)), 7);
		var move = new ChatContext(1, 1, "도서관을 둘째 날로 옮겨줘", List.of(), null, trip);
		var suggested = new SuggestedVisit(20L, 2, nextDay, null, null, 1, "둘째 날로 이동", false);
		given(generator.generate(eq(move), eq(question), any(), isNull()))
			.willReturn(new Suggestion(List.of(suggested), List.of()));
		given(availability.validateDay(2L, nextDay)).willReturn(VisitAvailability.NEEDS_CONFIRMATION);

		var draft = proposals.propose(move, question).orElseThrow().draft();

		assertThat(draft.removedPlaceIds()).isEmpty();
		assertThat(draft.after().stream().filter(visit -> DAY.equals(visit.visitDate())))
			.extracting(Visit::sourcePlaceId).containsExactly(21L, 22L);
		assertThat(draft.after().stream().filter(visit -> nextDay.equals(visit.visitDate())))
			.extracting(Visit::sourcePlaceId).containsExactly(20L, 23L);
		assertThat(draft.after()).extracting(Visit::visitOrder).containsExactly(1, 2, 1, 2);
		assertThat(draft.after().getFirst().memo()).isEqualTo("입구 확인");
	}

	@Test
	void onlyRemovesExplicitlyIdentifiedVisits() {
		given(generator.generate(eq(context), any(), any(), isNull()))
			.willReturn(new Suggestion(List.of(), List.of(20L)),
				new Suggestion(List.of(), List.of(99L)));

		var draft = proposals.propose(context, question).orElseThrow().draft();

		assertThat(draft.after()).isEmpty();
		assertThat(draft.removedPlaceIds()).isEqualTo(Set.of(20L));
		assertThat(proposals.propose(context, question).orElseThrow().draft()).isNull();
	}

	@Test
	void usesTheRecommendedPlaceIdToCreateAnUntimedVisit() {
		var request = recommendedPlaceRequest(List.of(), "경주 황리단길", "황리단길 생활문화센터");
		given(availability.validateDay(31L, DAY)).willReturn(VisitAvailability.CLOSED_DAY);

		var draft = proposals.propose(request, recommendedPlaceQuestion("황리단길")).orElseThrow().draft();

		assertThat(draft.after()).singleElement().satisfies(visit -> {
			assertThat(visit.attractionId()).isEqualTo(31L);
			assertThat(visit.sourcePlaceId()).isNull();
			assertThat(visit.visitDate()).isEqualTo(DAY);
			assertThat(visit.startTime()).isNull();
			assertThat(visit.endTime()).isNull();
		});
		assertThat(draft.operatingWarnings()).singleElement().asString().contains("황리단길", "휴무");
		then(generator).shouldHaveNoInteractions();
		then(candidates).shouldHaveNoInteractions();
	}

	@Test
	void schedulesAnExistingUndatedVisitInsteadOfAddingADuplicate() {
		var undated = new TripContext.Visit(50L, 31L, "경주 황리단길", null, 1, "입구에서 만나기");
		var request = recommendedPlaceRequest(List.of(undated), "경주 황리단길", "황리단길 생활문화센터");
		given(availability.validateDay(31L, DAY)).willReturn(VisitAvailability.NEEDS_CONFIRMATION);

		var draft = proposals.propose(request, recommendedPlaceQuestion("황리단길")).orElseThrow().draft();

		assertThat(draft.after()).singleElement().satisfies(visit -> {
			assertThat(visit.sourcePlaceId()).isEqualTo(50L);
			assertThat(visit.visitDate()).isEqualTo(DAY);
			assertThat(visit.memo()).isEqualTo("입구에서 만나기");
		});
		assertThat(draft.operatingWarnings()).singleElement().asString().contains("황리단길", "해당 날짜에 방문 가능 여부는 확인이 필요합니다.");
		then(generator).shouldHaveNoInteractions();
	}

	@Test
	void asksWhichRecommendationWhenTheNameMatchesSeveralLocations() {
		var request = recommendedPlaceRequest(List.of(), "경주 황리단길", "부산 황리단길");
		var result = proposals.propose(request, recommendedPlaceQuestion("황리단길")).orElseThrow();

		assertThat(result.draft()).isNull();
		assertThat(result.message()).contains("경주 황리단길", "부산 황리단길");
		then(generator).shouldHaveNoInteractions();
	}

	@ParameterizedTest
	@CsvSource({
		"106, 보문관광단지 둘째날에 넣자, 보문관광단지",
		"107, 너가 추천해준 장소에서 보문관광단지를 우리 여행 일정 둘째날에 넣자, 경주 보문관광단지"
	})
	void addsARecommendationWhenTheModelMistakesTheRequestForAMove(long messageId, String text, String modelReference) {
		var request = bomunRequest(messageId, text, List.of());
		var destination = LocalDate.of(2026, 12, 25);
		given(availability.validateDay(31L, destination)).willReturn(VisitAvailability.CLOSED_DAY);

		var result = proposals.propose(request, interpretedBomunMove(modelReference)).orElseThrow();

		assertThat(result.message()).contains("Day 2 일정에 넣는 제안");
		assertThat(result.draft().after()).singleElement().satisfies(visit -> {
			assertThat(visit.attractionId()).isEqualTo(31L);
			assertThat(visit.sourcePlaceId()).isNull();
			assertThat(visit.visitDate()).isEqualTo(destination);
			assertThat(visit.startTime()).isNull();
		});
		assertThat(result.draft().operatingWarnings()).singleElement().asString().contains("경주 보문관광단지", "휴무");
		then(generator).shouldHaveNoInteractions();
		then(candidates).shouldHaveNoInteractions();
	}

	@Test
	void movesAnExistingVisitWhenTheSameRecommendationIsAlsoInContext() {
		var firstDay = LocalDate.of(2026, 12, 24);
		var destination = firstDay.plusDays(1);
		var existing = new TripContext.Visit(50L, 31L, "경주 보문관광단지", firstDay, 1, "입구에서 만나기");
		var request = bomunRequest(108, "경주 보문관광단지 둘째날로 옮겨줘", List.of(existing));
		var interpreted = interpretedBomunMove("경주 보문관광단지");
		given(availability.validateDay(31L, destination)).willReturn(VisitAvailability.NEEDS_CONFIRMATION);

		var result = proposals.propose(request, interpreted).orElseThrow();

		assertThat(result.message()).contains("Day 2로 옮기는 제안");
		assertThat(result.draft().after()).singleElement().satisfies(visit -> {
			assertThat(visit.sourcePlaceId()).isEqualTo(50L);
			assertThat(visit.visitDate()).isEqualTo(destination);
			assertThat(visit.memo()).isEqualTo("입구에서 만나기");
		});
		then(generator).shouldHaveNoInteractions();
		assertThat(result.draft().operatingWarnings()).singleElement().asString().contains("해당 날짜에 방문 가능 여부는 확인이 필요합니다.");
	}

	@Test
	void doesNotAddTheRecommendedPlaceWhenAnExplicitMoveHasNoExistingVisit() {
		var request = bomunRequest(109, "보문관광단지 둘째날로 옮겨줘", List.of());

		var result = proposals.propose(request, interpretedBomunMove("보문관광단지")).orElseThrow();

		assertThat(result.draft()).isNull();
		assertThat(result.message()).contains("옮길 방문을 찾지 못했어요");
		then(generator).shouldHaveNoInteractions();
		then(availability).shouldHaveNoInteractions();
	}

	private ChatContext bomunRequest(long messageId, String text, List<TripContext.Visit> visits) {
		var recommendations = List.of(
			new ChatReplyReference.Place(null, 30L, null, null, "경주시 관광특구"),
			new ChatReplyReference.Place(null, 31L, null, null, "경주 보문관광단지"));
		return new ChatContext(messageId, 1, text, List.of(), null,
			new TripContext(1, "경주", LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 26), visits, 7),
			new ChatContext.PreviousReply(105L, new ChatReplyReference(null, ChatReplyReference.Scope.PLACES, recommendations)));
	}

	private InterpretedQuestion interpretedBomunMove(String name) {
		return new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, null, null, null, 2, false,
			List.of(), List.of(), false, null, null, List.of(), new MoveRequest(null, name, null, null));
	}

	private ChatContext recommendedPlaceRequest(List<TripContext.Visit> visits, String... names) {
		var recommendations = IntStream.range(0, names.length)
			.mapToObj(index -> new ChatReplyReference.Place(null, 31L + index, null, null, names[index])).toList();
		return new ChatContext(2, 1, "여기서 황리단길 일정 첫날에 넣어줘", List.of(), null,
			new TripContext(1, "경주", DAY, DAY.plusDays(1), visits, 7),
			new ChatContext.PreviousReply(1L, new ChatReplyReference(null, ChatReplyReference.Scope.PLACES, recommendations)));
	}

	private InterpretedQuestion recommendedPlaceQuestion(String name) {
		return new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, name, null, null, 1, false,
			List.of(), List.of(), false, null, Ranking.PLACE_NAME, List.of(name));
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
		given(generator.generate(context, exact, List.of(station, park), null))
			.willReturn(new Suggestion(List.of(existing, visit(21, DAY, 10, 11, 2, false), visit(22, DAY, 11, 12, 3, false)), List.of()));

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

	@ParameterizedTest
	@ValueSource(strings = {"곱창골목", "곱창골묵", "곱창골모", "곱창골모목"})
	void matchesAnAbbreviatedOrMisspelledNameWithinTheSourceDay(String name) {
		var trip = new TripContext(1, "대구", DAY, DAY.plusDays(1), List.of(
			new TripContext.Visit(20, 2, "안지랑 곱창골목", DAY, 1),
			new TripContext.Visit(21, 2, "안지랑 곱창골목", DAY.plusDays(1), 1),
			new TripContext.Visit(22, 3, "백련사", DAY, 2)), 7);
		var request = new ChatContext(1, 1, name + "을 둘째 날로 옮겨줘", List.of(), null, trip);
		var interpreted = moveQuestion(name, null);
		var resolved = new ResolvedMove(20, DAY.plusDays(1));
		given(generator.generate(request, interpreted, List.of(), resolved)).willReturn(new Suggestion(List.of(
			new SuggestedVisit(20L, 2, DAY.plusDays(1), null, null, 1, "이동", false),
			new SuggestedVisit(22L, 3, DAY.plusDays(1), null, null, 2, "무관한 방문", false)), List.of()));
		given(availability.validateDay(2L, DAY.plusDays(1))).willReturn(VisitAvailability.AVAILABLE);

		var draft = proposals.propose(request, interpreted).orElseThrow().draft();

		assertThat(draft.after()).extracting(Visit::sourcePlaceId).containsExactly(22L, 21L, 20L);
		assertThat(draft.after().getFirst().visitDate()).isEqualTo(DAY);
		assertThat(draft.after().getLast().visitDate()).isEqualTo(DAY.plusDays(1));
		then(candidates).shouldHaveNoInteractions();
	}

	@ParameterizedTest
	@ValueSource(strings = {"곱창골목", "곱창골묵"})
	void namesBothMatchingVisitsWhenTheSourceDayIsAmbiguous(String name) {
		var trip = new TripContext(1, "대구", DAY, DAY.plusDays(1), List.of(
			new TripContext.Visit(20, 2, "안지랑 곱창골목", DAY, 1),
			new TripContext.Visit(21, 3, "서문 곱창골목", DAY, 2)));
		var request = new ChatContext(1, 1, name + "을 옮겨줘", List.of(), null, trip);

		var result = proposals.propose(request, moveQuestion(name, null)).orElseThrow();

		assertThat(result.draft()).isNull();
		assertThat(result.message()).contains("Day1 1번째 안지랑 곱창골목", "Day1 2번째 서문 곱창골목");
		then(generator).shouldHaveNoInteractions();
		then(candidates).shouldHaveNoInteractions();
	}

	@Test
	void resolvesARepeatedVisitByTheDayAndOrderTheUserConfirms() {
		var trip = new TripContext(1, "대구", DAY, DAY.plusDays(1), List.of(
			new TripContext.Visit(20, 2, "안지랑 곱창골목", DAY, 1),
			new TripContext.Visit(21, 2, "안지랑 곱창골목", DAY, 2)));
		var request = new ChatContext(1, 1, "Day1의 두 번째 방문을 옮겨줘",
			List.of(new ConversationTurn("곱창골목을 둘째 날로 옮겨줘", "어느 방문을 옮길까요?")), null, trip);
		var interpreted = new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, null, null, null, 2, false,
			List.of(), List.of(), false, null, null, List.of(), new MoveRequest(1, null, null, 2));
		var resolved = new ResolvedMove(21, DAY.plusDays(1));
		given(generator.generate(request, interpreted, List.of(), resolved)).willReturn(new Suggestion(List.of(
			new SuggestedVisit(21L, 2, DAY.plusDays(1), null, null, 1, "이동", false)), List.of()));
		given(availability.validateDay(2L, DAY.plusDays(1))).willReturn(VisitAvailability.AVAILABLE);

		var draft = proposals.propose(request, interpreted).orElseThrow().draft();

		assertThat(draft.after().getFirst().sourcePlaceId()).isEqualTo(20L);
		assertThat(draft.after().getFirst().visitDate()).isEqualTo(DAY);
		assertThat(draft.after().getLast().sourcePlaceId()).isEqualTo(21L);
		assertThat(draft.after().getLast().visitDate()).isEqualTo(DAY.plusDays(1));
	}

	@Test
	void resolvesTheEarlierConversationReferenceToAVisitOnTheSourceDay() {
		var trip = new TripContext(1, "대구", DAY, DAY.plusDays(1), List.of(
			new TripContext.Visit(20, 2, "안지랑 곱창골목", DAY, 1),
			new TripContext.Visit(21, 3, "백련사", DAY, 2)));
		var request = new ChatContext(1, 1, "아까 추천한 곳을 둘째 날로 옮겨줘",
			List.of(new ConversationTurn("어디서 식사하지?", "안지랑 곱창골목을 추천해요."),
				new ConversationTurn("공원도 있어?", "근처 공원이 있어요.")), null, trip);
		var interpreted = moveQuestion(null, "안지랑 곱창골목");
		var resolved = new ResolvedMove(20, DAY.plusDays(1));
		given(generator.generate(request, interpreted, List.of(), resolved)).willReturn(new Suggestion(List.of(
			new SuggestedVisit(20L, 2, DAY.plusDays(1), null, null, 1, "이동", false)), List.of()));
		given(availability.validateDay(2L, DAY.plusDays(1))).willReturn(VisitAvailability.AVAILABLE);

		var draft = proposals.propose(request, interpreted).orElseThrow().draft();

		assertThat(draft.after().getLast().sourcePlaceId()).isEqualTo(20L);
		then(candidates).shouldHaveNoInteractions();
	}

	@Test
	void doesNotMoveAVisitOnlyMentionedOnAnotherDay() {
		var trip = new TripContext(1, "대구", DAY, DAY.plusDays(1), List.of(
			new TripContext.Visit(20, 2, "안지랑 곱창골목", DAY.plusDays(1), 1)));
		var request = new ChatContext(1, 1, "아까 말한 곳을 둘째 날로 옮겨줘",
			List.of(new ConversationTurn("어디서 식사하지?", "안지랑 곱창골목을 추천해요.")), null, trip);

		var result = proposals.propose(request, moveQuestion(null, "안지랑 곱창골목")).orElseThrow();

		assertThat(result.draft()).isNull();
		assertThat(result.message()).contains("Day1 일정", "찾지 못했어요");
		then(generator).shouldHaveNoInteractions();
	}

	@Test
	void rejectsAGeneratedMoveToAnUnrequestedDate() {
		var timed = new ChatContext(1, 1, "궁을 둘째 날 오후로 옮겨줘", List.of(), null, context.trip());
		var interpreted = moveQuestion("궁", null);
		given(generator.generate(timed, interpreted, List.of(), new ResolvedMove(20, DAY.plusDays(1))))
			.willReturn(new Suggestion(List.of(new SuggestedVisit(20L, 2, DAY, null, null, 1, "이동", false)), List.of()));

		assertThat(proposals.propose(timed, interpreted).orElseThrow().draft()).isNull();
	}

	@Test
	void asksForTheDestinationWhenItIsMissingAndRejectsDaysOutsideTheTrip() {
		var move = new MoveRequest(1, "궁", null, null);

		assertThat(proposals.propose(context, moveQuestionForDay(null, move)).orElseThrow().message()).contains("몇 일차");
		assertThat(proposals.propose(context, moveQuestionForDay(3, move)).orElseThrow().message()).contains("여행 기간");
		assertThat(proposals.propose(context, moveQuestionForDay(1, move)).orElseThrow().message()).contains("이미 Day1");
		then(generator).shouldHaveNoInteractions();
	}

	@Test
	void listsAmbiguousPlacesFromTheLatestConversationWithoutMovingEitherVisit() {
		var trip = new TripContext(1, "대구", DAY, DAY.plusDays(1), List.of(
			new TripContext.Visit(20, 2, "안지랑 곱창골목", null, 1),
			new TripContext.Visit(21, 3, "백련사", DAY, 1)));
		var request = new ChatContext(1, 1, "아까 말한 곳을 둘째 날로 옮겨줘",
			List.of(new ConversationTurn("어디에 가지?", "안지랑 곱창골목과 백련사를 추천해요.")), null, trip);
		var interpreted = moveQuestionForDay(2, new MoveRequest(null, null, null, null));

		var result = proposals.propose(request, interpreted).orElseThrow();

		assertThat(result.draft()).isNull();
		assertThat(result.message()).contains("날짜 미지정", "백련사", "어느 방문");
		then(generator).shouldHaveNoInteractions();
	}

	@Test
	void resolvesAPlaceMentionedInTheConversationSummary() {
		var request = new ChatContext(1, 1, "아까 말한 곳을 둘째 날로 옮겨줘",
			List.of(), "첫째 날에 궁을 방문하기로 했어요.", context.trip());
		var interpreted = moveQuestion(null, null);
		given(generator.generate(request, interpreted, List.of(), new ResolvedMove(20, DAY.plusDays(1))))
			.willReturn(new Suggestion(List.of(new SuggestedVisit(20L, 2, DAY.plusDays(1), null, null, 1, "이동", false)), List.of()));
		given(availability.validateDay(2L, DAY.plusDays(1))).willReturn(VisitAvailability.AVAILABLE);

		assertThat(proposals.propose(request, interpreted).orElseThrow().draft().after()).singleElement()
			.satisfies(visit -> assertThat(visit.sourcePlaceId()).isEqualTo(20L));
	}

	@Test
	void requiresAContextualNameToActuallyAppearInTheConversation() {
		var interpreted = moveQuestion(null, "궁");

		var result = proposals.propose(context, interpreted).orElseThrow();

		assertThat(result.draft()).isNull();
		then(generator).shouldHaveNoInteractions();
	}

	@Test
	void rejectsAProposalThatRemovesAnyVisitDuringAMove() {
		var timed = new ChatContext(1, 1, "궁을 둘째 날 오후로 옮겨줘", List.of(), null, context.trip());
		var interpreted = moveQuestion("궁", null);
		var moved = new SuggestedVisit(20L, 2, DAY.plusDays(1), null, null, 1, "이동", false);
		given(generator.generate(timed, interpreted, List.of(), new ResolvedMove(20, DAY.plusDays(1))))
			.willReturn(new Suggestion(List.of(moved), List.of(20L)),
				new Suggestion(List.of(), List.of()));

		assertThat(proposals.propose(timed, interpreted).orElseThrow().draft()).isNull();
		assertThat(proposals.propose(timed, interpreted).orElseThrow().draft()).isNull();
	}

	@Test
	void movesThePreviouslyShownVisitToTheDayExplicitlyGivenInTheFollowUp() {
		var trip = new TripContext(1, "대구", DAY, DAY.plusDays(2), List.of(
			new TripContext.Visit(20, 2, "백련사", DAY.plusDays(1), 1),
			new TripContext.Visit(21, 3, "도시숲", DAY, 1)), 7);
		var reference = new ChatReplyReference(2,
			ChatReplyReference.Scope.VISIT,
			List.of(new ChatReplyReference.Place(20L, 2, 2, 1, "백련사")));
		var request = new ChatContext(2, 1, "이거 day3으로 옮기자", List.of(), null, trip,
			new ChatContext.PreviousReply(1, reference));
		var interpreted = new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, null, null, null, null, false,
			List.of(), List.of(), false, null, null, List.of(), new MoveRequest(null, null, "이거", null));
		given(generator.generate(request, interpreted, List.of(), new ResolvedMove(20, DAY.plusDays(2))))
			.willReturn(new Suggestion(List.of(new SuggestedVisit(20L, 2, DAY.plusDays(2), null, null, 2, "이동", false)), List.of()));
		given(availability.validateDay(2L, DAY.plusDays(2))).willReturn(VisitAvailability.AVAILABLE);

		var draft = proposals.propose(request, interpreted).orElseThrow().draft();

		assertThat(draft.after()).extracting(Visit::sourcePlaceId).containsExactly(21L, 20L);
		assertThat(draft.after().getLast().visitDate()).isEqualTo(DAY.plusDays(2));
		then(candidates).shouldHaveNoInteractions();
	}

	@Test
	void movesTheVisitSelectedBySourceDayAndOrderEvenWhenTheModelOmitsTheMoveFields() {
		var trip = new TripContext(1, "대구", DAY, DAY.plusDays(2), List.of(
			new TripContext.Visit(20, 2, "이월드 눈썰매장", DAY.plusDays(2), 1),
			new TripContext.Visit(21, 3, "도시숲", DAY, 1),
			new TripContext.Visit(22, 4, "백련사", DAY.plusDays(2), 2)));
		var request = new ChatContext(2, 1, "day3의 첫번째 방문이 어딘지 확인해보고 이걸 day1으로 옮기자", List.of(), null, trip);
		var interpreted = new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, null, null, null, null, false,
			List.of(), List.of(), true, "장소명을 알려 주세요.");
		given(generator.generate(request, interpreted, List.of(), new ResolvedMove(20, DAY)))
			.willReturn(new Suggestion(List.of(new SuggestedVisit(20L, 2, DAY, null, null, 2, "이동", false)), List.of()));
		given(availability.validateDay(2L, DAY)).willReturn(VisitAvailability.AVAILABLE);

		var draft = proposals.propose(request, interpreted).orElseThrow().draft();

		assertThat(draft.after()).extracting(Visit::sourcePlaceId).containsExactly(21L, 20L, 22L);
		assertThat(draft.after().get(1).visitDate()).isEqualTo(DAY);
		assertThat(draft.after().getLast().visitDate()).isEqualTo(DAY.plusDays(2));
	}

	private InterpretedQuestion moveQuestionForDay(Integer destination, MoveRequest move) {
		return new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, null, null, null, destination, false,
			List.of(), List.of(), false, null, null, List.of(), move);
	}

	private InterpretedQuestion moveQuestion(String placeReference, String contextPlaceReference) {
		return moveQuestionForDay(2, new MoveRequest(1, placeReference, contextPlaceReference, null));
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
		given(generator.generate(eq(context), any(), any(), isNull())).willReturn(new Suggestion(List.of(visits), List.of()));
	}

	private SuggestedVisit visit(long attractionId, LocalDate date, int start, int end, int order, boolean revisit) {
		return new SuggestedVisit(null, attractionId, date, LocalTime.of(start, 0), LocalTime.of(end, 0), order,
			"여행 동선에 가까움", revisit);
	}
}
