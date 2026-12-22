package com.njoytrip.adapter.integration.chat;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;

import com.openai.core.Timeout;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import okhttp3.Interceptor;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ChatClientFactory {

	static ChatClient create(URI endpoint, String model, String key, JsonMapper jsonMapper) {
		if (!"https".equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null
			|| model.isBlank() || key.isBlank()) {
			throw new IllegalArgumentException("GMS 호출용 HTTPS URL, 모델, API 키를 설정하세요.");
		}
		return createClient(endpoint, model, key, jsonMapper);
	}

	static ChatClient createClient(URI endpoint, String model, String key, JsonMapper jsonMapper) {
		var timeout = Timeout.builder().connect(Duration.ofSeconds(3)).read(Duration.ofSeconds(30)).build();
		var chatModel = OpenAiChatModel.builder()
			.options(OpenAiChatOptions.builder().baseUrl(endpoint.resolve("/").toString()).model(model)
				.apiKey(key).maxRetries(0).build())
			.httpClientBuilderCustomizer(builder -> builder.timeout(timeout)
				.interceptor(chain -> exchange(chain, endpoint, jsonMapper)))
			.build();
		return ChatClient.create(chatModel);
	}

	private static Response exchange(Interceptor.Chain chain, URI endpoint, JsonMapper jsonMapper) throws IOException {
		var request = chain.request();
		var requestBody = request.body();
		var buffer = new Buffer();
		requestBody.writeTo(buffer);
		var payload = jsonMapper.readTree(buffer.readUtf8());
		// Preserve the developer role used by the existing GMS request.
		((ObjectNode)payload.path("messages").path(0)).put("role", "developer");
		var body = RequestBody.create(jsonMapper.writeValueAsBytes(payload), requestBody.contentType());
		var upstream = request.newBuilder().url(endpoint.toString()).post(body).build();
		if (payload.path("stream").asBoolean()) {
			return chain.proceed(upstream);
		}
		try (var response = chain.proceed(upstream)) {
			var responseBody = response.body();
			byte[] bytes = responseBody.bytes();
			if (response.isSuccessful() && bytes.length != 0) {
				// Validate the original fields before Spring AI normalizes the response.
				var choice = jsonMapper.readTree(bytes).path("choices").path(0);
				var message = choice.path("message");
				if (!"stop".equals(choice.path("finish_reason").asString("")) || message.hasNonNull("refusal")
					|| !message.path("content").isString()) {
					throw new IllegalStateException("Incomplete chat summary response");
				}
			}
			return response.newBuilder().body(ResponseBody.create(bytes, responseBody.contentType())).build();
		}
	}
}
