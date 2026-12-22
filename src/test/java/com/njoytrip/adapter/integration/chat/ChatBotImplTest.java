package com.njoytrip.adapter.integration.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.ChatIntent;
import com.njoytrip.application.chat.InterpretedQuestion;
import com.njoytrip.application.chat.TripContext;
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

	private static Attraction attraction() {
		return Attraction.create(null, "속초시립박물관", "실내 전시", null, AttractionType.CULTURAL_FACILITY,
			new Coordinate(38.2, 128.5), "강원특별자치도 속초시", new OperatingInfo(null, "09:00~18:00", null, true));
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
