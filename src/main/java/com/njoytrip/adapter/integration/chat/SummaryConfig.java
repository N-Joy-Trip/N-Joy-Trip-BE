package com.njoytrip.adapter.integration.chat;

import java.net.URI;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.njoytrip.application.chat.required.ChatSummarizer;

import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "chat.summary.enabled", havingValue = "true")
class SummaryConfig {

	@Bean
	ChatSummarizer chatSummarizer(@Value("${chat.summary.url}") URI endpoint,
		@Value("${chat.summary.model}") String model, @Value("${chat.summary.api-key}") String key,
		JsonMapper jsonMapper) {
		if (!"https".equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null
			|| model.isBlank() || key.isBlank()) {
			throw new IllegalArgumentException("대화 요약용 HTTPS URL, 모델, API 키를 설정하세요.");
		}
		var client = Client.builder().apiKey(key).httpOptions(HttpOptions.builder()
			.baseUrl(endpoint.toString()).apiVersion("v1beta").timeout(30_000).build()).build();
		var chatModel = GoogleGenAiChatModel.builder().genAiClient(client)
			.options(GoogleGenAiChatOptions.builder().model(model).build()).build();
		return new ChatSummarizerImpl(ChatClient.create(chatModel), jsonMapper);
	}
}
