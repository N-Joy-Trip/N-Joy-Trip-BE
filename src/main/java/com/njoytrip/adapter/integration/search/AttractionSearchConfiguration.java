package com.njoytrip.adapter.integration.search;

import java.time.Duration;

import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.client.RestClient;

import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "attraction.search.enabled", havingValue = "true")
class AttractionSearchConfiguration {

	@Bean
	RestClient attractionSearchClient(@Value("${attraction.search.url}") String url,
		@Value("${attraction.search.signing-region:}") String region) {
		var client = RestClient.builder().baseUrl(url).requestFactory(requestFactory(Duration.ofSeconds(15)));
		if (!region.isBlank()) {
			client.requestInterceptor(new OpenSearchRequestSigner(DefaultCredentialsProvider.builder().build(), region));
		}
		return client.build();
	}

	@Bean
	RestClient attractionIndexClient(@Qualifier("attractionSearchClient") RestClient searchClient) {
		return searchClient.mutate().requestFactory(requestFactory(Duration.ofSeconds(60))).build();
	}

	private SimpleClientHttpRequestFactory requestFactory(Duration readTimeout) {
		var factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(Duration.ofSeconds(2));
		factory.setReadTimeout(readTimeout);
		return factory;
	}

	@Bean
	@ConditionalOnProperty(name = "attraction.search.reindex-on-startup", havingValue = "true")
	ApplicationRunner attractionSearchStartup(ElasticsearchAttractionIndexer indexer) {
		return args -> indexer.rebuild();
	}

	@Bean
	Step attractionSearchReindexStep(JobRepository jobRepository, ElasticsearchAttractionIndexer indexer) {
		return new StepBuilder("attractionSearchReindexStep", jobRepository).tasklet((contribution, context) -> {
			indexer.rebuild();
			return RepeatStatus.FINISHED;
		}).build();
	}

	@Bean(defaultCandidate = false)
	ThreadPoolTaskScheduler attractionSearchScheduler() {
		var scheduler = new ThreadPoolTaskScheduler();
		scheduler.setThreadNamePrefix("attraction-search-");
		return scheduler;
	}
}
