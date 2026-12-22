package com.njoytrip.adapter.integration.chat;

import java.net.URI;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.njoytrip.application.chat.required.ChatQuestionInterpreter;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "chat.interpretation.enabled", havingValue = "true")
class QuestionInterpreterConfig {

	@Bean
	ChatQuestionInterpreter chatQuestionInterpreter(
		@Value("${chat.interpretation.url}") URI endpoint,
		@Value("${chat.interpretation.model}") String model,
		@Value("${chat.interpretation.api-key}") String key) {
		if (!"https".equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null
			|| model.isBlank() || key.isBlank()) {
			throw new IllegalArgumentException("질문 해석용 HTTPS URL, 모델, API 키를 설정하세요.");
		}
		var factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(Duration.ofSeconds(3));
		factory.setReadTimeout(Duration.ofSeconds(30));
		var client = RestClient.builder().requestFactory(factory)
			.defaultHeaders(headers -> headers.setBearerAuth(key)).build();
		return new SsafyQuestionInterpreter(client, endpoint, model);
	}
}
