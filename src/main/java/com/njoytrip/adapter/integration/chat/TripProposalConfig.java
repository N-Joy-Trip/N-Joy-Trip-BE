package com.njoytrip.adapter.integration.chat;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.njoytrip.application.attraction.provider.OperatingHoursNormalizer;
import com.njoytrip.application.chat.required.TripProposalGenerator;

import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "chat.proposal.enabled", havingValue = "true")
class TripProposalConfig {

	@Bean
	TripProposalGenerator tripProposalGenerator(@Value("${chat.interpretation.url}") URI endpoint,
		@Value("${chat.interpretation.model}") String model, @Value("${chat.interpretation.api-key}") String key,
		JsonMapper jsonMapper) {
		return new TripProposalGeneratorImpl(ChatClientFactory.create(endpoint, model, key, jsonMapper), jsonMapper);
	}

	@Bean
	OperatingHoursNormalizer operatingHoursNormalizer(@Value("${chat.interpretation.url}") URI endpoint,
		@Value("${chat.interpretation.model}") String model, @Value("${chat.interpretation.api-key}") String key,
		JsonMapper jsonMapper) {
		return new OperatingHoursNormalizerImpl(ChatClientFactory.create(endpoint, model, key, jsonMapper), jsonMapper);
	}
}
