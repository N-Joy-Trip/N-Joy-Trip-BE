package com.njoytrip.adapter.integration.batch.attraction;

import java.time.Duration;

import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

import com.njoytrip.adapter.integration.batch.attraction.AttractionApiClient.TourAttraction;
import com.njoytrip.domain.attraction.Attraction;

@Configuration(proxyBeanMethods = false)
class AttractionSyncStepConfig {

	@Bean
	Step attractionSyncStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
		AttractionApiReader attractionApiReader, AttractionSyncProcessor attractionSyncProcessor,
		AttractionSyncWriter attractionSyncWriter) {
		return new StepBuilder("attractionSyncStep", jobRepository)
			.<TourAttraction, Attraction>chunk(200)
			.reader(attractionApiReader)
			.processor(attractionSyncProcessor)
			.writer(attractionSyncWriter)
			.transactionManager(transactionManager)
			.build();
	}

	@Bean
	AttractionApiClient attractionApiClient(@Value("${attraction.tour-api.base-url}") String baseUrl,
		@Value("${attraction.tour-api.service-key}") String serviceKey) {
		var factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(Duration.ofSeconds(5));
		factory.setReadTimeout(Duration.ofSeconds(15));
		RestClient restClient = RestClient.builder().requestFactory(factory).build();
		return new AttractionApiClient(restClient, baseUrl, serviceKey);
	}

	@Bean
	@StepScope
	AttractionApiReader attractionApiReader(AttractionApiClient attractionApiClient) {
		return new AttractionApiReader(attractionApiClient);
	}
}
