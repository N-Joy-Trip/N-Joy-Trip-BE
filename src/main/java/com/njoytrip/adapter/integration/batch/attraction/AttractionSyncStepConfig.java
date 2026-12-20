package com.njoytrip.adapter.integration.batch.attraction;

import java.time.Duration;

import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.listener.StepExecutionListener;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

import com.njoytrip.adapter.integration.batch.attraction.AttractionApiClient.TourAttraction;
import com.njoytrip.application.attraction.AttractionDetailSync;
import com.njoytrip.application.attraction.required.AttractionDetailsSourceException;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.domain.attraction.Attraction;

import lombok.extern.slf4j.Slf4j;

@Configuration(proxyBeanMethods = false)
@Slf4j
class AttractionSyncStepConfig {

	@Bean
	Step attractionSyncStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
		AttractionApiReader attractionApiReader, AttractionSyncProcessor attractionSyncProcessor,
		AttractionSyncWriter attractionSyncWriter,
		@Qualifier("attractionSyncListener") StepExecutionListener listener) {
		return new StepBuilder("attractionSyncStep", jobRepository)
			.<TourAttraction, Attraction>chunk(200)
			.reader(attractionApiReader)
			.processor(attractionSyncProcessor)
			.writer(attractionSyncWriter)
			.transactionManager(transactionManager)
			.listener(listener)
			.build();
	}

	@Bean
	StepExecutionListener attractionSyncListener(AttractionApiClient client, AttractionRepository attractions,
		AttractionDetailSync detailSync, @Value("${attraction.detail.batch-size:20}") int batchSize,
		@Value("${attraction.detail.request-delay:1s}") Duration delay) {
		return new StepExecutionListener() {
			@Override
			public ExitStatus afterStep(StepExecution execution) {
				if (execution.getStatus() != BatchStatus.COMPLETED || !client.isConfigured() || batchSize <= 0) {
					return execution.getExitStatus();
				}

				try {
					syncDetails(attractions, detailSync, batchSize, delay);
					return execution.getExitStatus();
				} catch (InterruptedException exception) {
					Thread.currentThread().interrupt();
					execution.setStatus(BatchStatus.STOPPED);
					return ExitStatus.STOPPED;
				} catch (RuntimeException exception) {
					execution.setStatus(BatchStatus.FAILED);
					execution.addFailureException(exception);
					return ExitStatus.FAILED.addExitDescription(exception);
				}
			}
		};
	}

	private void syncDetails(AttractionRepository attractions, AttractionDetailSync detailSync, int batchSize,
		Duration delay) throws InterruptedException {
		var pending = attractions.findPendingDetails(PageRequest.ofSize(batchSize));
		int processed = 0;
		for (Attraction attraction : pending) {
			if (processed > 0) {
				Thread.sleep(delay);
			}
			try {
				detailSync.sync(attraction);
			} catch (AttractionDetailsSourceException exception) {
				log.warn("관광지 상세 수집 중단 id={} 완료={} 원인={}", attraction.getId(), processed, exception.getMessage());
				break;
			}
			processed++;
		}
		log.info("관광지 상세 수집 대상={} 완료={}", pending.size(), processed);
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
