package com.njoytrip.adapter.integration.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.chat.ChatContext.ConversationTurn;

import tools.jackson.databind.json.JsonMapper;

class ChatSummarizerImplTest {

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	@Test
	void sendsPreviousSummaryAndNewTurns() throws Exception {
		try (var server = new ChatTestServer(jsonMapper)) {
			server.completion("새 요약");
			var summarizer = new ChatSummarizerImpl(server.client("test-model"), jsonMapper);
			var turns = List.of(new ConversationTurn("실내가 좋아요", "박물관은 어떠세요?"));
			assertThat(summarizer.summarize("장거리 도보 제외", turns)).isEqualTo("새 요약");
			var messages = server.request().path("messages");
			assertThat(messages.path(0).path("role").asString()).isEqualTo("developer");
			var input = jsonMapper.readTree(messages.path(1).path("content").asString());
			assertThat(input.path("previousSummary").asString()).isEqualTo("장거리 도보 제외");
			assertThat(input.path("turns")).hasSize(1);
		}
	}

	@Test
	void rejectsRefusalEvenWithText() throws Exception {
		try (var server = new ChatTestServer(jsonMapper)) {
			server.completion("stop", Map.of("content", "요약", "refusal", ""));
			var summarizer = new ChatSummarizerImpl(server.client("test-model"), jsonMapper);
			assertThatThrownBy(() -> summarizer.summarize(null, List.of())).isInstanceOf(IllegalStateException.class)
				.hasNoCause();
		}
	}

	@Test
	void rejectsEmptyResponse() throws Exception {
		try (var server = new ChatTestServer(jsonMapper)) {
			server.respond(200, "");
			var summarizer = new ChatSummarizerImpl(server.client("test-model"), jsonMapper);
			assertThatThrownBy(() -> summarizer.summarize(null, List.of())).isInstanceOf(IllegalStateException.class);
		}
	}
}
