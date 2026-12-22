package com.njoytrip.adapter.integration.search;

import java.net.URI;
import java.time.Duration;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@Profile("prod")
@ConditionalOnProperty(name = {"attraction.embedding.enabled", "attraction.search.enabled"}, havingValue = "true")
class ProductionVectorSearchConfig {

	static final String MODEL = "text-embedding-3-small";
	static final String INDEX = "njoytrip-attraction-vectors-openai-small-1024-v1";

	@Bean
	EmbeddingModel attractionEmbeddingModel(@Value("${attraction.embedding.base-url}") URI baseUrl,
		@Value("${chat.interpretation.api-key}") String key) {
		if (!"https".equalsIgnoreCase(baseUrl.getScheme()) || baseUrl.getHost() == null || key.isBlank()) {
			throw new IllegalArgumentException("임베딩 API의 HTTPS 주소와 키를 설정하세요.");
		}
		return createModel(baseUrl, key);
	}

	static EmbeddingModel createModel(URI baseUrl, String key) {
		return OpenAiEmbeddingModel.builder()
			.options(OpenAiEmbeddingOptions.builder().baseUrl(baseUrl.toString()).apiKey(key).model(MODEL)
				.dimensions(AttractionVectorIndex.DIMENSIONS).maxRetries(0).timeout(Duration.ofSeconds(10)).build())
			.build();
	}

	@Bean
	AttractionVectorIndex attractionVectorIndex(@Qualifier("attractionEmbeddingModel") EmbeddingModel embeddingModel,
		@Qualifier("attractionSearchClient") RestClient searchClient,
		@Qualifier("attractionIndexClient") RestClient indexClient, JsonMapper jsonMapper) {
		return new AttractionVectorIndex(AttractionVectorIndex.Engine.OPENSEARCH, embeddingModel, searchClient,
			indexClient, jsonMapper, INDEX, MODEL);
	}
}
