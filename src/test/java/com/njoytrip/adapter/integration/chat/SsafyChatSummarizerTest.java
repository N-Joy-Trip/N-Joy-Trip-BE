package com.njoytrip.adapter.integration.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.njoytrip.application.chat.ChatContext.ConversationTurn;

import tools.jackson.databind.json.JsonMapper;

class SsafyChatSummarizerTest {

	private static final URI URL = URI.create("https://example.test/v1/chat/completions");
	private static final List<ConversationTurn> TURNS =
		List.of(new ConversationTurn("조용한 실내가 좋아요", "박물관을 후보로 볼 수 있어요"));

	private final RestClient.Builder builder = RestClient.builder();
	private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
	private final SsafyChatSummarizer summarizer = new SsafyChatSummarizer(builder.build(), URL, "test-model");

	@Test
	void sendsPreviousSummaryAndOnlyTheNewTurns() {
		server.expect(requestTo(URL)).andExpect(jsonPath("$.model").value("test-model"))
			.andExpect(jsonPath("$.messages[0].role").value("developer"))
			.andExpect(request -> {
				var body = ((org.springframework.mock.http.client.MockClientHttpRequest) request).getBodyAsString();
				var mapper = JsonMapper.builder().build();
				var input = mapper.readTree(mapper.readTree(body).path("messages").path(1).path("content").asString());
				assertThat(input.path("previousSummary").asString()).isEqualTo("장거리 도보 제외");
				assertThat(input.path("turns").size()).isEqualTo(1);
				assertThat(input.path("turns").path(0).path("question").asString()).isEqualTo(TURNS.getFirst().question());
			})
			.andRespond(withSuccess("""
				{"choices":[{"finish_reason":"stop","message":{"content":"장거리 도보 제외, 조용한 실내 선호"}}]}
				""", MediaType.APPLICATION_JSON));

		assertThat(summarizer.summarize("장거리 도보 제외", TURNS)).isEqualTo("장거리 도보 제외, 조용한 실내 선호");
		server.verify();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"",
		"{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"partial\"}}]}",
		"{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"refusal\":\"refused\"}}]}",
		"{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":null}}]}"
	})
	void rejectsIncompleteResponse(String response) {
		server.expect(requestTo(URL)).andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
		assertThatThrownBy(() -> summarizer.summarize(null, TURNS)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void hidesProviderErrorBody() {
		server.expect(requestTo(URL)).andRespond(withServerError().body("private dialogue"));
		assertThatThrownBy(() -> summarizer.summarize(null, TURNS))
			.isInstanceOf(IllegalStateException.class).hasMessageNotContaining("private dialogue").hasNoCause();
	}
}
