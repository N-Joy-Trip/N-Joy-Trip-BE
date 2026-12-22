package com.njoytrip.adapter.integration.chat;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.njoytrip.application.chat.required.ChatBot;

import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "chat.enabled", havingValue = "true")
class ChatAnswerConfig {

	@Bean
	ChatBot chatBot(@Value("${chat.interpretation.url}") URI endpoint,
		@Value("${chat.interpretation.model}") String model, @Value("${chat.interpretation.api-key}") String key,
		JsonMapper jsonMapper) {
		return new ChatBotImpl(ChatClientFactory.create(endpoint, model, key, jsonMapper), jsonMapper);
	}
}
