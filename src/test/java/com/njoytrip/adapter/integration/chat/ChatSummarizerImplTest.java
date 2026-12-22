package com.njoytrip.adapter.integration.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.njoytrip.application.chat.ChatContext.ConversationTurn;

import tools.jackson.databind.json.JsonMapper;

class ChatSummarizerImplTest {

	private static final String MODEL = "gemini-3.1-flash-lite";
	private static final String PATH = "/v1beta/models/" + MODEL + ":generateContent";

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	@Test
	void configuresGeminiSummarizer() {
		assertThat(new SummaryConfig().chatSummarizer(URI.create("https://example.com"), MODEL, "test", jsonMapper))
			.isInstanceOf(ChatSummarizerImpl.class);
	}

	@ParameterizedTest
	@CsvSource({"http://example.com, gemini, test", "https:/, gemini, test",
		"https://example.com, '', test", "https://example.com, gemini, ''"})
	void rejectsInvalidConfiguration(String url, String model, String key) {
		assertThatThrownBy(() -> new SummaryConfig().chatSummarizer(URI.create(url), model, key, jsonMapper))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void sendsPreviousSummaryAndNewTurns() throws Exception {
		try (var server = new ChatTestServer(jsonMapper)) {
			respond(server, "STOP", "새 요약");
			var summarizer = summarizer(server);
			var turns = List.of(new ConversationTurn("실내가 좋아요. tester@example.com", "박물관은 어떠세요?"));
			assertThat(summarizer.summarize("장거리 도보 제외", turns)).isEqualTo("새 요약");
			var request = server.request();
			assertThat(request.at("/systemInstruction/parts/0/text").asString()).contains("5000자");
			String prompt = request.at("/contents/0/parts/0/text").asString();
			assertThat(prompt).doesNotContain("tester@example.com");
			var input = jsonMapper.readTree(prompt);
			assertThat(input.path("previousSummary").asString()).isEqualTo("장거리 도보 제외");
			assertThat(input.path("turns")).hasSize(1);
		}
	}

	@Test
	void rejectsTruncatedSummary() throws Exception {
		try (var server = new ChatTestServer(jsonMapper)) {
			respond(server, "MAX_TOKENS", "요약");
			var summarizer = summarizer(server);
			assertThatThrownBy(() -> summarizer.summarize(null, List.of())).isInstanceOf(IllegalStateException.class)
				.hasMessage("Incomplete chat summary response");
		}
	}

	@Test
	void rejectsEmptyResponse() throws Exception {
		try (var server = new ChatTestServer(jsonMapper)) {
			server.respond(PATH, 200, "{}");
			var summarizer = summarizer(server);
			assertThatThrownBy(() -> summarizer.summarize(null, List.of())).isInstanceOf(IllegalStateException.class);
		}
	}

	@Test
	void rejectsBlankSummary() throws Exception {
		try (var server = new ChatTestServer(jsonMapper)) {
			respond(server, "STOP", " ");
			assertThatThrownBy(() -> summarizer(server).summarize(null, List.of()))
				.isInstanceOf(IllegalStateException.class).hasMessage("Incomplete chat summary response");
		}
	}

	private void respond(ChatTestServer server, String finishReason, String text) {
		var content = Map.of("role", "model", "parts", List.of(Map.of("text", text)));
		var candidate = Map.of("index", 0, "finishReason", finishReason, "content", content);
		server.respond(PATH, 200, jsonMapper.writeValueAsString(Map.of("candidates", List.of(candidate))));
	}

	private ChatSummarizerImpl summarizer(ChatTestServer server) {
		var client = Client.builder().apiKey("test").httpOptions(HttpOptions.builder()
			.baseUrl(server.baseUrl()).apiVersion("v1beta").build()).build();
		var model = GoogleGenAiChatModel.builder().genAiClient(client)
			.options(GoogleGenAiChatOptions.builder().model(MODEL).build()).build();
		return new ChatSummarizerImpl(ChatClient.create(model), jsonMapper);
	}
}
