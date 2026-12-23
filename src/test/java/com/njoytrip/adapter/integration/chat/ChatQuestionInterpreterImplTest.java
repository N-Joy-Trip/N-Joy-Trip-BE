package com.njoytrip.adapter.integration.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.ChatIntent;
import com.njoytrip.application.chat.InterpretedQuestion;
import com.njoytrip.application.chat.TripContext;
import com.njoytrip.domain.attraction.enums.AttractionType;

import tools.jackson.databind.json.JsonMapper;

class ChatQuestionInterpreterImplTest {

	private static final URI URL = URI.create("https://gms.ssafy.io/gmsapi/api.openai.com/v1/chat/completions");
	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final LocalDate START = LocalDate.of(2026, 7, 1);
	private static final ChatContext CONTEXT = new ChatContext(42, 7, "비 오면?",
		List.of(new ChatContext.ConversationTurn("둘째 날은?", "속초 해변에 가보세요.")), "장거리 도보 제외",
		new TripContext(1, "속초", START, START.plusDays(1),
			List.of(new TripContext.Visit(3, 9, "해변", START.plusDays(1), 1))));
	private static final String RESULT = """
		{"intent":"RECOMMENDATION","searchQuery":"실내 전시","region":"속초","type":"CULTURAL_FACILITY",
		 "targetDay":2,"parkingRequired":false,"constraints":["장거리 도보 제외"],"preferences":["실내"],
		 "needsClarification":false,"clarificationQuestion":null,"ranking":"SEMANTIC","placeNames":[],"move":null,"visitOrder":null,"lookupScope":null,"placeScope":null,"nearbyPlace":null}
		""";


	private ChatTestServer server;
	private ChatQuestionInterpreterImpl interpreter;

	@BeforeEach
	void setUp() throws Exception {
		server = new ChatTestServer(JSON);
		interpreter = new ChatQuestionInterpreterImpl(server.client("gpt-5.4-mini"), JSON);
	}

	@AfterEach
	void stop() {
		server.close();
	}

	@Test
	void sendsContextOnceAndConvertsSearchCriteria() {
		server.completion(RESULT);

		var result = interpreter.interpret(CONTEXT);
		assertThat(result.targetDay()).isEqualTo(2);
		assertThat(result.constraints()).containsExactly("장거리 도보 제외");
		assertThat(result.preferences()).containsExactly("실내");
		assertThat(result.toCriteria(10)).contains(new Criteria("실내 전시", "속초", AttractionType.CULTURAL_FACILITY, 10, false, Ranking.SEMANTIC));
		var payload = server.request();
		assertThat(server.authorization()).isEqualTo("Bearer test");
		assertThat(payload.path("model").asString()).isEqualTo("gpt-5.4-mini");
		assertThat(payload.path("messages").path(0).path("role").asString()).isEqualTo("developer");
		assertThat(payload.path("messages").path(0).path("content").asString())
			.contains("[기능 선택]", "[기능별 입력]", "[헷갈리는 경계]");
		assertThat(payload.path("messages").path(1).path("content").asString()).isEqualTo(JSON.writeValueAsString(CONTEXT));
		assertThat(payload.path("response_format").path("json_schema").path("strict").asBoolean()).isTrue();
	}

	@Test
	void parsesAnAdministrativeAreaAndLandmarkSeparatelyFromCafePreferences() {
		server.completion(RESULT.replace("실내 전시", "분위기 좋은 카페")
			.replace("속초", "경주").replace("CULTURAL_FACILITY", "SHOPPING")
			.replace("\"nearbyPlace\":null", "\"nearbyPlace\":\"황리단길\""));

		var interpreted = interpreter.interpret(CONTEXT);
		var criteria = interpreted.toCriteria(10).orElseThrow();

		assertThat(criteria.region()).isEqualTo("경주");
		assertThat(criteria.nearbyPlace()).isEqualTo("황리단길");
		assertThat(criteria.type()).isEqualTo(AttractionType.RESTAURANT);
		assertThat(criteria.query()).isEqualTo("분위기 좋은 카페");
		assertThat(criteria.cafeRequested()).isTrue();
	}

	@Test
	void parsesDifferentSourceAndDestinationDaysAndKeepsTheOriginalPlaceReference() {
		server.completion("""
			{"intent":"MODIFY_ITINERARY","searchQuery":null,"region":null,"type":null,
			 "targetDay":2,"parkingRequired":false,"constraints":[],"preferences":[],
			 "needsClarification":false,"clarificationQuestion":null,"ranking":null,"placeNames":[],
			 "move":{"sourceDay":1,"placeReference":"곱창골묵","contextPlaceReference":null,"sourceVisitOrder":null},"visitOrder":null,"lookupScope":null,"placeScope":null,"nearbyPlace":null}
			""");

		var result = interpreter.interpret(CONTEXT);

		assertThat(result.move()).isEqualTo(new InterpretedQuestion.MoveRequest(1, "곱창골묵", null, null));
		assertThat(result.targetDay()).isEqualTo(2);
		assertThat(result.needsClarification()).isFalse();
		assertThat(result.toCriteria(10)).isEmpty();
	}


	@Test
	void identifiesAMemoLookupWithoutTouristSearch() {
		server.completion("""
			{"intent":"VISIT_MEMO","searchQuery":"도시 숲","region":null,"type":null,
			 "targetDay":1,"parkingRequired":false,"constraints":[],"preferences":[],
			 "needsClarification":false,"clarificationQuestion":null,"ranking":null,"placeNames":[],
			 "move":null,"visitOrder":2,"lookupScope":"VISIT","placeScope":null,"nearbyPlace":null}
			""");

		var result = interpreter.interpret(CONTEXT);

		assertThat(result.intent()).isEqualTo(ChatIntent.VISIT_MEMO);
		assertThat(result.targetDay()).isEqualTo(1);
		assertThat(result.visitOrder()).isEqualTo(2);
		assertThat(result.searchQuery()).isEqualTo("도시 숲");
		assertThat(result.toCriteria(5)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"ITINERARY_INFO", "NEXT_VISIT"})
	void acceptsSavedItineraryLookupsWithoutSendingThemToPlaceSearch(String intent) {
		server.completion("""
			{"intent":"%s","searchQuery":null,"region":null,"type":null,
			 "targetDay":1,"parkingRequired":false,"constraints":[],"preferences":[],
			 "needsClarification":false,"clarificationQuestion":null,"ranking":null,"placeNames":[],
			 "move":null,"visitOrder":null,"lookupScope":null,"placeScope":null,"nearbyPlace":null}
			""".formatted(intent));

		var result = interpreter.interpret(CONTEXT);

		assertThat(result.intent().isItineraryLookup()).isTrue();
		assertThat(result.targetDay()).isEqualTo(1);
		assertThat(result.toCriteria(5)).isEmpty();
	}

	@Test
	void ignoresPlaceNamesForARecommendation() {
		server.completion(RESULT.replace("\"placeNames\":[]", "\"placeNames\":[\"해맞이 공원\",\"이월드\"]"));
		assertThat(interpreter.interpret(CONTEXT).placeNames()).isEmpty();
		assertThat(server.request().path("messages").path(0).path("content").asString())
			.contains("새 장소 후보나 활동 아이디어", "두 장소는 검색의 기준");
	}

	@Test
	void asksOnlyForMissingInformationWithoutSearch() {
		var question = new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, null, "속초", null, null, false,
			List.of(), List.of(), true, "며칠 차 일정을 바꿀까요?");
		server.completion(JSON.writeValueAsString(question));
		var result = interpreter.interpret(CONTEXT);
		assertThat(result).isEqualTo(question);
		assertThat(result.toCriteria(10)).isEmpty();
	}

	@Test
	void skipsSearchForOtherIntent() {
		var result = new InterpretedQuestion(ChatIntent.OTHER, null, null, null, null, false, List.of(), List.of(), false, null);
		assertThat(result.toCriteria(10)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "null", "bad JSON", "[]"})
	void rejectsInvalidContent(String content) {
		expectInvalid(content);
	}

	@ParameterizedTest
	@ValueSource(strings = {"0", "3"})
	void rejectsDayOutsideTrip(String day) {
		expectInvalid(RESULT.replace(":2,", ":" + day + ","));
	}

	@Test
	void removesInferredTypeForNamedPlace() {
		var content = RESULT.replace("RECOMMENDATION", "PLACE_INFO").replace("실내 전시", "경복궁").replace("속초", "서울");
		server.completion(content);
		assertThat(interpreter.interpret(CONTEXT).toCriteria(5)).contains(new Criteria("경복궁", "서울", null, 5, false, Ranking.PLACE_NAME));
	}

	@Test
	void propagatesRequiredParkingToSearch() {
		var content = RESULT.replace("parkingRequired\":false", "parkingRequired\":true");
		server.completion(content);
		assertThat(interpreter.interpret(CONTEXT).toCriteria(5).orElseThrow().parkingRequired()).isTrue();
	}

	@Test
	void blocksUnresolvedNearbySearchEvenWhenModelOmitsClarification() {
		var content = RESULT.replace("\"속초\"", "null").replace("실내 전시", "근처 맛집");
		server.completion(content);
		var context = new ChatContext(1, 2, "거기 근처 맛집 추천해줘", List.of(), null,
			new TripContext(3, "여행", null, null, List.of()));
		var result = interpreter.interpret(context);
		assertThat(result.needsClarification()).isTrue();
		assertThat(result.toCriteria(5)).isEmpty();
	}

	@Test
	void asksForThePlaceInsteadOfSearchingTheUnresolvedInstruction() {
		var content = RESULT.replace("RECOMMENDATION", "MODIFY_ITINERARY").replace("\"실내 전시\"", "null");
		server.completion(content);

		var result = interpreter.interpret(CONTEXT);

		assertThat(result.needsClarification()).isTrue();
		assertThat(result.toCriteria(5)).isEmpty();
	}

	@Test
	void keepsMultipleNamedRecommendationsWithoutAGenericSearch() {
		var result = new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, null, "경주", null, null, false,
			List.of(), List.of(), false, null, Ranking.PLACE_NAME, List.of("동방역", "물너울공원"));
		server.completion(JSON.writeValueAsString(result));

		var interpreted = interpreter.interpret(CONTEXT);

		assertThat(interpreted.placeNames()).containsExactly("동방역", "물너울공원");
		assertThat(interpreted.toCriteria(5)).isEmpty();
	}

	@Test
	void rejectsUnsupportedType() {
		expectInvalid(RESULT.replace("CULTURAL_FACILITY", "FESTIVAL"));
	}

	@Test
	void rejectsMissingQuestion() {
		expectInvalid(RESULT.replace("needsClarification\":false", "needsClarification\":true"));
	}

	@Test
	void rejectsEmptyQuery() {
		expectInvalid(RESULT.replace("실내 전시", " "));
	}

	@Test
	void rejectsTruncatedAnswer() {
		server.completion("length", java.util.Map.of("content", RESULT));
		assertThatThrownBy(() -> interpreter.interpret(CONTEXT)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void avoidsExposingErrorBodyToWorker() {
		server.respond(500, "private dialogue");
		assertThatThrownBy(() -> interpreter.interpret(CONTEXT)).isInstanceOf(IllegalStateException.class)
			.hasMessageNotContaining("private dialogue").hasNoCause();
	}

	@Test
	void requiresCredentialsWhenEnabled() {
		assertThatThrownBy(() -> new QuestionInterpreterConfig().chatQuestionInterpreter(URL, "gpt-5.4-mini", "", JSON))
			.isInstanceOf(IllegalArgumentException.class);
	}

	private void expectInvalid(String content) {
		server.completion(content);
		assertThatThrownBy(() -> interpreter.interpret(CONTEXT)).isInstanceOf(IllegalStateException.class);
	}

}
