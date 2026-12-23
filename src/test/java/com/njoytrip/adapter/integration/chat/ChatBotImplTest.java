package com.njoytrip.adapter.integration.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.ChatIntent;
import com.njoytrip.application.chat.InterpretedQuestion;
import com.njoytrip.application.chat.TripContext;
import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.application.chat.required.ChatBot.RecommendedPlace;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;

import tools.jackson.databind.json.JsonMapper;

class ChatBotImplTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final ChatContext CONTEXT = new ChatContext(1, 2, "속초에 실내 갈 곳 있어?", List.of(), null,
		new TripContext(3, "속초 여행", null, null, List.of()));
	private static final InterpretedQuestion QUESTION = new InterpretedQuestion(ChatIntent.RECOMMENDATION,
		"실내 전시", "속초", null, null, false, List.of("실내"), List.of(), false, null, Ranking.SEMANTIC);

	@Test
	void streamsModelDeltasBeforeUpstreamFinishes() throws Exception {
		var firstDelivered = new CountDownLatch(1);
		try (var server = new ChatTestServer(JSON)) {
			var bot = new ChatBotImpl(server.client("gpt-5.4-mini"), JSON);
			server.stream(chunk(Map.of("role", "assistant", "content", "박물관을 "), null),
				chunk(Map.of("content", "추천해요."), null) + chunk(Map.of(), "stop") + "data: [DONE]\n\n",
				() -> await(firstDelivered));
			var chunks = new ArrayList<String>();
			bot.streamAnswer(CONTEXT, QUESTION, List.of(attraction()), text -> {
				chunks.add(text);
				firstDelivered.countDown();
			});

			assertThat(chunks).containsExactly("박물관을 ", "추천해요.");
			assertThat(server.request().path("stream").asBoolean()).isTrue();
			var prompt = JSON.readTree(server.request().path("messages").get(1).path("content").asString());
			assertThat(prompt.path("candidates").get(0).path("name").asString()).isEqualTo("속초시립박물관");
			assertThat(prompt.path("candidates").get(0).path("operatingHours").asString()).isEqualTo("09:00~18:00");
		}
	}

	@Test
	void rejectsTruncatedModelAnswers() throws Exception {
		try (var server = new ChatTestServer(JSON)) {
			server.stream(chunk(Map.of("role", "assistant", "content", "미완료"), null),
				chunk(Map.of(), "length") + "data: [DONE]\n\n", () -> {});
			var bot = new ChatBotImpl(server.client("gpt-5.4-mini"), JSON);

			assertThatThrownBy(() -> bot.streamAnswer(CONTEXT, QUESTION, List.of(attraction()), text -> {}))
				.isInstanceOf(IllegalStateException.class);
		}
	}

	@Test
	void requestsStructuredSummariesWithThePlacesAndTheirFacts() throws Exception {
		try (var server = new ChatTestServer(JSON)) {
			server.completion("""
				{"recommendations":[{"attractionId":42,"summary":"실내 전시를 관람할 수 있고 주차 가능한 박물관이에요."}]}
				""");
			var bot = new ChatBotImpl(server.client("gpt-5.4-mini"), JSON);

			assertThat(bot.recommend(CONTEXT, QUESTION, List.of(attraction())))
				.containsExactly(new RecommendedPlace(42L, "실내 전시를 관람할 수 있고 주차 가능한 박물관이에요."));
			var request = server.request();
			var prompt = JSON.readTree(request.path("messages").get(1).path("content").asString());
			var candidate = prompt.path("candidates").get(0);
			assertThat(candidate.path("attractionId").asLong()).isEqualTo(42L);
			assertThat(candidate.path("description").asString()).isEqualTo("실내 전시");
			assertThat(candidate.path("parkingAvailable").asBoolean()).isTrue();
			assertThat(request.path("response_format").path("json_schema").path("strict").asBoolean()).isTrue();
		}
	}

	@Test
	void rejectsInvalidRecommendationPayload() throws Exception {
		try (var server = new ChatTestServer(JSON)) {
			server.completion("""
				{"recommendations":[{"attractionId":42,"reason":"요약 필드가 없습니다."}]}
				""");
			var bot = new ChatBotImpl(server.client("gpt-5.4-mini"), JSON);
			assertThatThrownBy(() -> bot.recommend(CONTEXT, QUESTION, List.of(attraction())))
				.isInstanceOf(IllegalStateException.class);
		}
	}

	@Test
	void requestsEvidenceAndASeparateDecisionForEachCandidate() throws Exception {
		try (var server = new ChatTestServer(JSON)) {
			server.completion("""
				{"assessments":[{"attractionId":42,"decision":"UNKNOWN","evidence":[],"summary":null},
				  {"attractionId":43,"decision":"MATCHES","evidence":[{"field":"FACILITIES","quote":"전시실"}],"summary":null}]}
				""");
			var bot = new ChatBotImpl(server.client("gpt-5.4-mini"), JSON);
			var candidates = List.of(
				new ChatBot.FilterCandidate(42, "공원", Map.of(ChatBot.EvidenceField.DESCRIPTION, "숲길")),
				new ChatBot.FilterCandidate(43, "전시관", Map.of(ChatBot.EvidenceField.FACILITIES, "실내 전시실")));

			assertThat(bot.assessPlaces(CONTEXT, QUESTION, candidates)).extracting(ChatBot.PlaceAssessment::decision)
				.containsExactly(ChatBot.FilterDecision.UNKNOWN, ChatBot.FilterDecision.MATCHES);
			var payload = server.request();
			var prompt = JSON.readTree(payload.path("messages").get(1).path("content").asString());
			assertThat(prompt.path("candidates").get(1).path("facts").path("FACILITIES").asString()).isEqualTo("실내 전시실");
			assertThat(payload.path("response_format").path("json_schema").path("name").asString()).isEqualTo("place_filter_assessments");
		}
	}

	private static Attraction attraction() {
		var attraction = Attraction.create(null, "속초시립박물관", "실내 전시", null, AttractionType.CULTURAL_FACILITY,
			new Coordinate(38.2, 128.5), "강원특별자치도 속초시", new OperatingInfo(null, "09:00~18:00", null, true));
		ReflectionTestUtils.setField(attraction, "id", 42L);
		return attraction;
	}

	private static String chunk(Map<String, String> delta, String finishReason) {
		var choice = JSON.createObjectNode().put("index", 0).set("delta", JSON.valueToTree(delta));
		choice.put("finish_reason", finishReason);
		return "data: " + JSON.writeValueAsString(Map.of("id", "test", "object", "chat.completion.chunk",
			"created", 1700000000, "model", "test-model", "choices", List.of(choice))) + "\n\n";
	}

	private static void await(CountDownLatch latch) {
		try {
			if (!latch.await(5, TimeUnit.SECONDS)) {
				throw new IllegalStateException("First chunk was buffered");
			}
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(exception);
		}
	}
}
