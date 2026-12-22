package com.njoytrip.adapter.integration.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.ChatIntent;
import com.njoytrip.application.chat.InterpretedQuestion;
import com.njoytrip.application.chat.TripContext;
import com.njoytrip.domain.attraction.enums.AttractionType;

import tools.jackson.databind.json.JsonMapper;

class SsafyQuestionInterpreterTest {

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
		 "needsClarification":false,"clarificationQuestion":null}
		""";

	private final RestClient.Builder builder = RestClient.builder().defaultHeaders(h -> h.setBearerAuth("test"));
	private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
	private final SsafyQuestionInterpreter interpreter = new SsafyQuestionInterpreter(builder.build(), URL, "gpt-5.4-mini");

	@Test
	void sendsContextOnceAndConvertsSearchCriteria() {
		server.expect(requestTo(URL)).andExpect(header("Authorization", "Bearer test"))
			.andExpect(jsonPath("$.model").value("gpt-5.4-mini"))
			.andExpect(jsonPath("$.messages[0].role").value("developer"))
			.andExpect(jsonPath("$.messages[1].content").value(JSON.writeValueAsString(CONTEXT)))
			.andExpect(jsonPath("$.response_format.json_schema.strict").value(true))
			.andRespond(withSuccess(completion(RESULT), MediaType.APPLICATION_JSON));

		var result = interpreter.interpret(CONTEXT);
		assertThat(result.targetDay()).isEqualTo(2);
		assertThat(result.constraints()).containsExactly("장거리 도보 제외");
		assertThat(result.preferences()).containsExactly("실내");
		assertThat(result.toCriteria(10)).contains(new Criteria("실내 전시", "속초", AttractionType.CULTURAL_FACILITY, 10));
		server.verify();
	}

	@Test
	void asksOnlyForMissingInformationWithoutSearch() {
		var question = new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, null, "속초", null, null, false,
			List.of(), List.of(), true, "며칠 차 일정을 바꿀까요?");
		server.expect(requestTo(URL)).andRespond(withSuccess(completion(JSON.writeValueAsString(question)),
			MediaType.APPLICATION_JSON));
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
		server.expect(requestTo(URL)).andRespond(withSuccess(completion(content), MediaType.APPLICATION_JSON));
		assertThat(interpreter.interpret(CONTEXT).toCriteria(5)).contains(new Criteria("경복궁", "서울", null, 5));
	}

	@Test
	void propagatesRequiredParkingToSearch() {
		var content = RESULT.replace("parkingRequired\":false", "parkingRequired\":true");
		server.expect(requestTo(URL)).andRespond(withSuccess(completion(content), MediaType.APPLICATION_JSON));
		assertThat(interpreter.interpret(CONTEXT).toCriteria(5).orElseThrow().parkingRequired()).isTrue();
	}

	@Test
	void blocksUnresolvedNearbySearchEvenWhenModelOmitsClarification() {
		var content = RESULT.replace("\"속초\"", "null").replace("실내 전시", "근처 맛집");
		server.expect(requestTo(URL)).andRespond(withSuccess(completion(content), MediaType.APPLICATION_JSON));
		var context = new ChatContext(1, 2, "거기 근처 맛집 추천해줘", List.of(), null,
			new TripContext(3, "여행", null, null, List.of()));
		var result = interpreter.interpret(context);
		assertThat(result.needsClarification()).isTrue();
		assertThat(result.toCriteria(5)).isEmpty();
	}

	@Test
	void usesOriginalRequestWhenModificationQueryIsNull() {
		var content = RESULT.replace("RECOMMENDATION", "MODIFY_ITINERARY").replace("\"실내 전시\"", "null");
		server.expect(requestTo(URL)).andRespond(withSuccess(completion(content), MediaType.APPLICATION_JSON));
		var context = new ChatContext(1, 2, "둘째 날 해변을 실내 문화시설로 바꿔줘", List.of(), null, CONTEXT.trip());
		var criteria = interpreter.interpret(context).toCriteria(5).orElseThrow();
		assertThat(criteria).isEqualTo(new Criteria(context.question(), "속초", AttractionType.CULTURAL_FACILITY, 5));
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
		server.expect(requestTo(URL)).andRespond(withSuccess(completion(RESULT).replace("stop", "length"),
			MediaType.APPLICATION_JSON));
		assertThatThrownBy(() -> interpreter.interpret(CONTEXT)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void avoidsExposingErrorBodyToWorker() {
		server.expect(requestTo(URL)).andRespond(withServerError().body("private dialogue"));
		assertThatThrownBy(() -> interpreter.interpret(CONTEXT)).isInstanceOf(IllegalStateException.class)
			.hasMessageNotContaining("private dialogue").hasNoCause();
	}

	@Test
	void requiresCredentialsWhenEnabled() {
		assertThatThrownBy(() -> new QuestionInterpreterConfig().chatQuestionInterpreter(URL, "gpt-5.4-mini", ""))
			.isInstanceOf(IllegalArgumentException.class);
	}

	private void expectInvalid(String content) {
		server.expect(requestTo(URL)).andRespond(withSuccess(completion(content), MediaType.APPLICATION_JSON));
		assertThatThrownBy(() -> interpreter.interpret(CONTEXT)).isInstanceOf(IllegalStateException.class);
	}

	private String completion(String content) {
		return JSON.writeValueAsString(Map.of("choices", List.of(Map.of("finish_reason", "stop",
			"message", Map.of("content", content)))));
	}
}
