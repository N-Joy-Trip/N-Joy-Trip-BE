package com.njoytrip.application.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.application.chat.InterpretedQuestion.LookupScope;
import com.njoytrip.application.chat.InterpretedQuestion.PlaceScope;
import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.application.chat.required.ChatBot.Evidence;
import com.njoytrip.application.chat.required.ChatBot.EvidenceField;
import com.njoytrip.application.chat.required.ChatBot.FilterDecision;
import com.njoytrip.application.chat.required.ChatBot.PlaceAssessment;
import com.njoytrip.application.chat.required.ChatBot.RecommendedPlace;
import com.njoytrip.domain.chat.ChatReplyReference;
import com.njoytrip.domain.chat.ChatReplyReference.Place;
import com.njoytrip.domain.chat.ChatReplyReference.Scope;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.common.Image;
import org.springframework.test.util.ReflectionTestUtils;
import com.njoytrip.domain.attraction.enums.AttractionType;

class ChatAnswerServiceTest {

	private final ChatContext context = new ChatContext(1, 2, "속초 실내 전시 추천해줘", List.of(), null, null);
	private final InterpretedQuestion question = new InterpretedQuestion(ChatIntent.RECOMMENDATION, "실내 전시",
		"속초", AttractionType.CULTURAL_FACILITY, null, true, List.of("실내"), List.of(), false, null, Ranking.SEMANTIC);
	private final Criteria criteria = new Criteria("실내 전시", "속초", AttractionType.CULTURAL_FACILITY, 10, true,
		Ranking.SEMANTIC);
	private final AttractionCandidateFinder finder = mock(AttractionCandidateFinder.class);
	private final ChatBot bot = mock(ChatBot.class);
	private final AttractionRepository repository = mock(AttractionRepository.class);
	private final ChatAnswerService answers = new ChatAnswerService(Optional.of(finder), bot, repository, mock(ChatHistoryAnswer.class));

	@Test
	void usesModelSummariesAndCandidateIdsWithoutSendingReasonsInTheChatBody() {
		var first = place(2, "같은 이름", "첫 번째 장소 소개", "https://example.com/sol.jpg");
		var second = place(1, "같은 이름", "두 번째 장소 소개", null);
		var third = place(3, "산책로", null, null);
		var candidates = List.of(second, first, third);
		given(finder.findCandidates(criteria)).willReturn(candidates);
		given(bot.recommend(context, question, candidates)).willReturn(List.of(
			new RecommendedPlace(99, "검색 후보 밖 장소"),
			new RecommendedPlace(2, " 숲길과\n 전시실이 있는 문화공간이에요. "),
			new RecommendedPlace(2, "중복 장소"),
			new RecommendedPlace(1, "길".repeat(121)),
			new RecommendedPlace(3, null)));
		var body = new StringBuilder();

		var cards = answers.stream(context, question, body::append).recommendations();

		assertThat(body.toString()).isEqualTo("추천 장소를 골랐어요.");
		assertThat(cards).extracting(card -> card.attractionId()).containsExactly(2L, 1L, 3L);
		assertThat(cards.getFirst().imageUrl()).isEqualTo("https://example.com/sol.jpg");
		assertThat(cards.getFirst().summary()).isEqualTo("숲길과 전시실이 있는 문화공간이에요.");
		assertThat(cards.get(1).summary()).isNull();
		assertThat(cards.getLast().summary()).isNull();
		then(bot).should().recommend(context, question, candidates);
		then(bot).shouldHaveNoMoreInteractions();
	}

	@Test
	void respondsWithoutCardsWhenTheModelDoesNotSelectAPlace() {
		var candidates = List.of(place(1, "박물관", null, null));
		given(finder.findCandidates(criteria)).willReturn(candidates);
		given(bot.recommend(context, question, candidates)).willReturn(List.of());
		var body = new StringBuilder();

		assertThat(answers.stream(context, question, body::append).recommendations()).isEmpty();
		assertThat(body.toString()).isEqualTo("조건에 맞는 추천 장소를 찾지 못했어요.");
	}

	@Test
	void asksForTheVisitWhenItsMemoCouldReferToMoreThanOneStop() {
		var day = LocalDate.of(2026, 12, 23);
		var trip = new TripContext(1, "대구", day, day.plusDays(1), List.of(
			new TripContext.Visit(20, 2, "대구 대표 도시숲", day, 1, "첫 방문"),
			new TripContext.Visit(21, 2, "대구 대표 도시숲", day, 2, "두 번째 방문")));
		assertThat(readMemo(trip, "도시 숲", 1, null)).contains("어느 방문", "1번째", "2번째");
		assertThat(readMemo(trip, null, 1, 2)).isEqualTo("두 번째 방문");
		assertThat(readMemo(trip, "도시 숲", 2, null)).contains("저장된 방문 장소가 없어요");
		assertThat(readMemo(trip, "도시 숲", 3, null)).contains("여행 기간");
		then(finder).shouldHaveNoInteractions();
		then(bot).shouldHaveNoInteractions();
	}

	@Test
	void distinguishesAnEmptySavedMemoFromAnAbsentMemo() {
		var trip = new TripContext(1, "대구", null, null, List.of(
			new TripContext.Visit(20, 2, "도시숲", null, 1),
			new TripContext.Visit(21, 3, "백련사", null, 2, "")));
		assertThat(readMemo(trip, "도시숲", null, null)).contains("저장된 메모가 없어요");
		assertThat(readMemo(trip, "백련사", null, null)).contains("저장된 메모가 비어 있어요");
		assertThat(readMemo(trip, "백련사", 1, null)).contains("여행 날짜가 아직 정해지지 않았어요");
	}

	private String readMemo(TripContext trip, String name, Integer day, Integer order) {
		var memoQuestion = new InterpretedQuestion(ChatIntent.VISIT_MEMO, name, null, null, day, false,
			List.of(), List.of(), false, null, null, List.of(), null, order);
		var output = new StringBuilder();
		answers.stream(new ChatContext(1, 2, "메모를 확인해줘", List.of(), null, trip), memoQuestion, output::append);
		return output.toString();
	}

	@Test
	void filtersOnlyThePlacesShownInThePreviousReplyAndKeepsTheirVisitIds() {
		var day = LocalDate.of(2026, 12, 23);
		var trip = new TripContext(7, "대구", day, day, List.of(
			new TripContext.Visit(20, 1, "도시숲", day, 1),
			new TripContext.Visit(21, 2, "박물관", day, 2)));
		var reference = new ChatReplyReference(1, Scope.ITINERARY,
			List.of(new Place(20L, 1, 1, 1, "도시숲"), new Place(21L, 2, 1, 2, "박물관")));
		var followUp = new ChatContext(2, 1, "이 중에서 야외 장소들만 추려줘", List.of(), null, trip,
			new ChatContext.PreviousReply(1, reference));
		var filter = new InterpretedQuestion(ChatIntent.FILTER_PLACES, "야외", null, null, null, false,
			List.of(), List.of(), false, null);
		var forest = place(1, "도시숲", "야외 산책로", null);
		var museum = place(2, "박물관", "실내 전시관", null);
		given(repository.findAllByIdIn(List.of(1L, 2L))).willReturn(List.of(museum, forest));
		given(bot.assessPlaces(eq(followUp), eq(filter), anyList())).willReturn(List.of(
			new PlaceAssessment(99L, FilterDecision.MATCHES, List.of(new Evidence(EvidenceField.DESCRIPTION, "야외")), null),
			new PlaceAssessment(1L, FilterDecision.MATCHES, List.of(new Evidence(EvidenceField.DESCRIPTION, "야외 산책로")), "야외 산책로가 있어요."),
			new PlaceAssessment(2L, FilterDecision.DOES_NOT_MATCH, List.of(new Evidence(EvidenceField.DESCRIPTION, "실내 전시관")), null)));

		var response = answers.stream(followUp, filter, text -> {});

		assertThat(response.recommendations()).extracting(card -> card.attractionId()).containsExactly(1L);
		assertThat(response.reference().places()).extracting(Place::visitId).containsExactly(20L);
		then(finder).shouldHaveNoInteractions();
	}

	@Test
	void treatsInventedEvidenceAndMissingAssessmentsAsUnknown() {
		var day = LocalDate.of(2026, 12, 23);
		var trip = new TripContext(7, "대구", day, day, List.of());
		var reference = new ChatReplyReference(1, Scope.PLACES,
			List.of(new Place(null, 1, 1, null, "공원"), new Place(null, 2, 1, null, "산책길")));
		var followUp = new ChatContext(2, 1, "실내 장소들은?", List.of(), null, trip, new ChatContext.PreviousReply(1, reference));
		var filter = new InterpretedQuestion(ChatIntent.FILTER_PLACES, "실내", null, null, null, false,
			List.of(), List.of(), false, null);
		given(repository.findAllByIdIn(List.of(1L, 2L))).willReturn(List.of(
			place(1, "공원", "야외 산책로", null), place(2, "산책길", "나무가 있는 길", null)));
		given(bot.assessPlaces(eq(followUp), eq(filter), anyList())).willReturn(List.of(
			new PlaceAssessment(1L, FilterDecision.MATCHES, List.of(new Evidence(EvidenceField.DESCRIPTION, "실내 공간")), null)));
		var answer = new StringBuilder();

		assertThat(answers.stream(followUp, filter, answer::append).recommendations()).isEmpty();
		assertThat(answer.toString()).contains("2곳은 자료가 부족해").doesNotContain("조건에 맞는 장소예요");
		then(finder).shouldHaveNoInteractions();
	}

	@Test
	void distinguishesVerifiedNonMatchesFromInsufficientInformation() {
		var reference = new ChatReplyReference(null, Scope.PLACES, List.of(new Place(null, 1, null, null, "공원")));
		var followUp = new ChatContext(2, 1, "실내 장소들은?", List.of(), null,
			new TripContext(7, "대구", null, null, List.of()), new ChatContext.PreviousReply(1, reference));
		var filter = new InterpretedQuestion(ChatIntent.FILTER_PLACES, "실내", null, null, null, false,
			List.of(), List.of(), false, null);
		given(repository.findAllByIdIn(List.of(1L))).willReturn(List.of(place(1, "공원", "야외 산책로", null)));
		given(bot.assessPlaces(eq(followUp), eq(filter), anyList())).willReturn(List.of(
			new PlaceAssessment(1L, FilterDecision.DOES_NOT_MATCH, List.of(new Evidence(EvidenceField.DESCRIPTION, "야외 산책로")), null)));
		var answer = new StringBuilder();

		assertThat(answers.stream(followUp, filter, answer::append).recommendations()).isEmpty();
		assertThat(answer.toString()).contains("조건에 맞는 장소가 없어요").doesNotContain("자료가 부족");
	}

	@Test
	void aVerifiedParkingRestrictionOverridesTheModelAssessment() {
		var reference = new ChatReplyReference(null, Scope.PLACES, List.of(new Place(null, 1, null, null, "전시관")));
		var followUp = new ChatContext(2, 1, "주차 가능한 곳만", List.of(), null,
			new TripContext(7, "대구", null, null, List.of()), new ChatContext.PreviousReply(1, reference));
		var filter = new InterpretedQuestion(ChatIntent.FILTER_PLACES, "주차 가능", null, null, null, true,
			List.of(), List.of(), false, null);
		var attraction = Attraction.create(null, "전시관", "인근에 공영 주차장이 있어요.", null,
			AttractionType.CULTURAL_FACILITY, new Coordinate(37.5, 127.0), "대구", new OperatingInfo(null, null, null, false));
		ReflectionTestUtils.setField(attraction, "id", 1L);
		given(repository.findAllByIdIn(List.of(1L))).willReturn(List.of(attraction));
		given(bot.assessPlaces(eq(followUp), eq(filter), anyList())).willReturn(List.of(
			new PlaceAssessment(1L, FilterDecision.MATCHES, List.of(new Evidence(EvidenceField.DESCRIPTION, "인근에 공영 주차장")), null)));
		var answer = new StringBuilder();

		assertThat(answers.stream(followUp, filter, answer::append).recommendations()).isEmpty();
		assertThat(answer.toString()).contains("조건에 맞는 장소가 없어요");
	}

	@Test
	void explicitDayUsesTheCurrentItineraryAndAnEmptyFilterKeepsThatScopeForTheNextCondition() {
		var day = LocalDate.of(2026, 12, 23);
		var trip = new TripContext(7, "대구", day, day.plusDays(1), List.of(
			new TripContext.Visit(12, 1045, "달성노을공원", day, 1),
			new TripContext.Visit(10, 19542, "이월드 눈썰매장", day, 2),
			new TripContext.Visit(17, 6679, "백련사", day.plusDays(1), 1)));
		var old = new ChatReplyReference(1, Scope.PLACES, List.of(new Place(17L, 6679, 1, 1, "백련사")));
		var context = new ChatContext(77, 1, "day1 일정 중 실내 장소들은 어디야", List.of(), null, trip,
			new ChatContext.PreviousReply(71, old));
		var indoor = new InterpretedQuestion(ChatIntent.FILTER_PLACES, "실내", null, null, 1, false,
			List.of("실내 장소"), List.of(), false, null);
		var park = Attraction.create(null, "달성노을공원", "야외 산책로", null, AttractionType.TOURIST_SPOT,
			new Coordinate(37.5, 127.0), "대구", new OperatingInfo(null, null, null, true));
		ReflectionTestUtils.setField(park, "id", 1045L);
		var sledding = place(19542, "이월드 눈썰매장", "야외 눈썰매", null);
		given(repository.findAllByIdIn(List.of(1045L, 19542L))).willReturn(List.of(sledding, park));
		given(bot.assessPlaces(eq(context), eq(indoor), anyList())).willReturn(List.of());

		var empty = answers.stream(context, indoor, text -> {});

		assertThat(empty.recommendations()).isEmpty();
		assertThat(empty.reference().scope()).isEqualTo(Scope.FILTER_SOURCE);
		assertThat(empty.reference().places()).extracting(Place::visitId).containsExactly(12L, 10L);

		var followUp = new ChatContext(78, 1, "그럼 주차 가능한 장소들은?", List.of(), null, trip,
			new ChatContext.PreviousReply(77, empty.reference()));
		var parking = new InterpretedQuestion(ChatIntent.FILTER_PLACES, "주차 가능한 장소", null, null, 1, true,
			List.of("주차 가능"), List.of(), false, null);
		given(bot.assessPlaces(eq(followUp), eq(parking), anyList())).willAnswer(call -> {
			List<com.njoytrip.application.chat.required.ChatBot.FilterCandidate> candidates = call.getArgument(2);
			assertThat(candidates).extracting(candidate -> candidate.attractionId()).containsExactly(19542L);
			return List.of();
		});
		var text = new StringBuilder();

		var result = answers.stream(followUp, parking, text::append);

		assertThat(result.recommendations()).extracting(card -> card.attractionId()).containsExactly(1045L);
		assertThat(text.toString()).contains("1곳은 자료가 부족");
		then(finder).shouldHaveNoInteractions();
	}

	@Test
	void asksWhichListToFilterWithoutRunningUnscopedSearch() {
		var filter = new InterpretedQuestion(ChatIntent.FILTER_PLACES, "야외", null, null, null, false,
			List.of(), List.of(), false, null);
		var body = new StringBuilder();
		var request = new ChatContext(1, 2, "그 목록 중 야외 장소는?", List.of(), null, context.trip());
		assertThat(answers.stream(request, filter, body::append).recommendations()).isEmpty();
		assertThat(body.toString()).contains("어떤 장소 목록");
		then(finder).shouldHaveNoInteractions();
		then(repository).shouldHaveNoInteractions();
		then(bot).shouldHaveNoInteractions();
	}

	@Test
	void searchesForNewRecommendationsEvenWhenTheModelInitiallyChoosesFiltering() {
		var trip = new TripContext(1, "대구", LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 24), List.of());
		var request = new ChatContext(1, 1, "day2에 갈만한 카페 추천해줘", List.of(), null, trip);
		var interpreted = new InterpretedQuestion(ChatIntent.FILTER_PLACES, "카페", "대구", AttractionType.RESTAURANT, 2,
			false, List.of(), List.of(), false, null, Ranking.BALANCED);
		var routed = interpreted.routePlaces(PlaceScope.SEARCH);
		var cafe = place(1, "카페공가", null, null);
		given(finder.findCandidates(new Criteria("카페", "대구", AttractionType.RESTAURANT, 10, false, Ranking.BALANCED, null, null, true)))
			.willReturn(List.of(cafe));
		given(bot.recommend(request, routed, List.of(cafe))).willReturn(List.of(new RecommendedPlace(1L, "카페예요.")));

		assertThat(answers.stream(request, interpreted, text -> {}).recommendations()).extracting(card -> card.attractionId())
			.containsExactly(1L);
		then(repository).shouldHaveNoInteractions();
	}

	@Test
	void keepsTheLandmarkOnlyForAnExplicitNearbySearchOrReference() {
		var interpreted = new InterpretedQuestion(ChatIntent.RECOMMENDATION, "분위기 좋은 카페", "경주",
			AttractionType.CULTURAL_FACILITY, null, false, List.of(), List.of(), false, null,
			Ranking.SEMANTIC, List.of(), null, null, null, PlaceScope.SEARCH, "황리단길");
		var nearby = interpreted.toCriteria(10, "황리단길 근처 분위기 좋은 카페 찾아줘").orElseThrow();
		assertThat(nearby.nearbyPlace()).isEqualTo("황리단길");
		assertThat(nearby.type()).isEqualTo(AttractionType.RESTAURANT);
		assertThat(interpreted.toCriteria(10, "그 근처에서 분위기 좋은 곳은?")).contains(nearby);

		var fresh = interpreted.toCriteria(10, "분위기 좋은 카페 찾아줘").orElseThrow();
		assertThat(fresh.nearbyPlace()).isNull();
		assertThat(fresh.region()).isEqualTo("경주");
	}

	@Test
	void keepsExplicitPreviousListFilteringSeparateFromNewSearch() {
		var reference = new ChatReplyReference(1, Scope.PLACES, List.of(new Place(null, 1, 1, null, "전시관")));
		var trip = new TripContext(7, "대구", LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 24), List.of());
		var request = new ChatContext(2, 1, "Day2에 갈 만한, 이 중 주차되는 장소 추천해줘", List.of(), null, trip,
			new ChatContext.PreviousReply(1, reference));
		var filter = new InterpretedQuestion(ChatIntent.RECOMMENDATION, "주차", null, null, 2, true, List.of(),
			List.of(), false, null, null, List.of(), null, null, null, PlaceScope.PREVIOUS_LIST);
		var attraction = Attraction.create(null, "전시관", null, null, AttractionType.CULTURAL_FACILITY,
			new Coordinate(37.5, 127.0), "대구", new OperatingInfo(null, null, null, true));
		ReflectionTestUtils.setField(attraction, "id", 1L);
		given(repository.findAllByIdIn(List.of(1L))).willReturn(List.of(attraction));

		assertThat(answers.stream(request, filter, text -> {}).recommendations()).extracting(card -> card.attractionId())
			.containsExactly(1L);
		then(finder).shouldHaveNoInteractions();
		then(bot).shouldHaveNoInteractions();
	}

	@Test
	void retrievesTheActivityFromTheWholeCurrentTripRatherThanThePreviousDayAnswer() {
		var day = LocalDate.of(2026, 12, 23);
		var trip = new TripContext(1, "대구", day, day.plusDays(1), List.of(
			new TripContext.Visit(10, 2, "카페공가", day.plusDays(1), 2, "아메리카노 마시기"),
			new TripContext.Visit(11, 3, "달성노을공원", day, 1, "노을 보면서 백덤블링하기"),
			new TripContext.Visit(12, 4, "곱창골목", day.plusDays(1), 1, "곱창 먹기")));
		var previous = new ChatContext.PreviousReply(90, new ChatReplyReference(2, Scope.ITINERARY,
			List.of(new Place(10L, 2, 2, 2, "카페공가"))));
		var question = new InterpretedQuestion(ChatIntent.ITINERARY_INFO, null, null, null, 2, false, List.of(),
			List.of(), false, null, null, List.of(), null, null, LookupScope.DAY);
		var text = new StringBuilder();
		var reply = answers.stream(new ChatContext(91, 1, "아메리카노 마시기로 한게 언제 어디서더라?", List.of(),
			null, trip, previous), question, text::append);
		assertThat(text.toString()).contains("Day2 2번째 카페공가").doesNotContain("곱창");
		assertThat(reply.itineraryContext()).doesNotContain("아메리카노");

		text.setLength(0);
		var other = new InterpretedQuestion(ChatIntent.OTHER, null, null, null, null, false, List.of(), List.of(), false, null);
		answers.stream(new ChatContext(92, 1, "그럼 노을 보면서 백덤블링하는건?", List.of(), null, trip, previous),
			other, text::append);
		assertThat(text.toString()).contains("Day1 1번째 달성노을공원").doesNotContain("카페공가");
		then(bot).shouldHaveNoInteractions();
	}

	private Attraction place(long id, String name, String description, String image) {
		var attraction = Attraction.create(null, name, description, image == null ? null : new Image(image),
			AttractionType.CULTURAL_FACILITY, new Coordinate(38.2, 128.5), "속초시", new OperatingInfo(null, null, null, null));
		ReflectionTestUtils.setField(attraction, "id", id);
		return attraction;
	}

	@Test
	void skipsSearchAndAnswerModelForOffTopicQuestions() {
		var offTopic = new InterpretedQuestion(ChatIntent.OFF_TOPIC, null, null, null, null, false,
			List.of(), List.of(), false, null);
		var output = new StringBuilder();

		assertThat(answers.stream(context, offTopic, output::append).recommendations()).isEmpty();
		assertThat(output.toString()).isEqualTo("여행과 관련된 질문을 해 주세요.");
		then(finder).shouldHaveNoInteractions();
		then(bot).shouldHaveNoInteractions();
	}

	@Test
	void keepsSearchContextWhenNoNearbyCandidatesAreFoundAndReusesItForADistanceRequest() {
		var original = new ChatContext(10, 2, "황리단길 근처 카페 찾아줘", List.of(), null,
			new TripContext(1, "경주", null, null, List.of()));
		var initial = new InterpretedQuestion(ChatIntent.RECOMMENDATION, "카페", "경주", AttractionType.RESTAURANT,
			null, false, List.of(), List.of(), false, null, Ranking.SEMANTIC, List.of(), null, null, null,
			PlaceScope.SEARCH, "황리단길");
		var nearby = initial.toCriteria(10, original.question()).orElseThrow();
		given(finder.findNearby(nearby)).willReturn(List.of());
		var empty = answers.stream(original, initial, text -> {});
		assertThat(empty.reference().places()).isEmpty();
		assertThat(empty.reference().search().nearbyPlace()).isEqualTo("황리단길");

		var followup = new ChatContext(11, 2, "그 근처에서 가장 가까운 카페 찾아줘", List.of(), null, original.trip(),
			new ChatContext.PreviousReply(10L, empty.reference()));
		var interpreted = new InterpretedQuestion(ChatIntent.RECOMMENDATION, "카페", null, null,
			null, false, List.of(), List.of(), false, null, Ranking.SEMANTIC);
		var closest = new Criteria("카페", "경주", AttractionType.RESTAURANT, 10, false, Ranking.NEAREST,
			"황리단길", null, true);
		given(finder.findNearby(closest)).willReturn(List.of(
			new AttractionCandidateFinder.NearbyAttraction(place(1, "첫 카페", null, null), 0.2),
			new AttractionCandidateFinder.NearbyAttraction(place(2, "둘째 카페", null, null), 0.7)));

		var cards = answers.stream(followup, interpreted, text -> {}).recommendations();
		assertThat(cards).extracting(card -> card.distanceKm()).containsExactly(0.2, 0.7);
		then(bot).shouldHaveNoInteractions();
	}

	@Test
	void asksForAnAnchorForNearestAndHandlesAnUnresolvableNamedAnchor() {
		var question = new InterpretedQuestion(ChatIntent.RECOMMENDATION, "카페", null, null,
			null, false, List.of(), List.of(), false, null, Ranking.SEMANTIC);
		var trip = new TripContext(1, "경주", null, null, List.of());
		var ask = new ChatContext(1, 1, "가장 가까운 카페 찾아줘", List.of(), null, trip);
		var output = new StringBuilder();
		assertThat(answers.stream(ask, question, output::append).recommendations()).isEmpty();
		assertThat(output.toString()).contains("어느 장소에서");
		then(finder).shouldHaveNoInteractions();

		var request = new ChatContext(2, 1, "없는 골목 근처 카페", List.of(), null, trip,
			new ChatContext.PreviousReply(1L, new ChatReplyReference(null, Scope.SEARCH, List.of(),
				new ChatReplyReference.Search("경주", "황리단길", AttractionType.RESTAURANT))));
		var candidate = new InterpretedQuestion(ChatIntent.RECOMMENDATION, "카페", null, null, null,
			false, List.of(), List.of(), false, null, Ranking.SEMANTIC, List.of(), null, null, null,
			PlaceScope.SEARCH, "없는 골목");
		given(finder.findNearby(candidate.toCriteria(10, request.question()).orElseThrow()))
			.willThrow(new AttractionCandidateFinder.NearbyPlaceUnavailable());
		output.setLength(0);

		assertThat(answers.stream(request, candidate, output::append).recommendations()).isEmpty();
		assertThat(output.toString()).contains("기준 장소를 특정하지 못했어요");
		then(bot).shouldHaveNoInteractions();
	}

	@Test
	void skipsTheModelWithoutGroundingCandidates() {
		given(finder.findCandidates(criteria)).willReturn(List.of());

		answers.stream(context, question, text -> {});

		then(bot).shouldHaveNoInteractions();
	}
}
