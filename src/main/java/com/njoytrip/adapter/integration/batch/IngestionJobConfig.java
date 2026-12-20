package com.njoytrip.adapter.integration.batch;

import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class IngestionJobConfig {

	@Bean
	Job attractionArticleJob(JobRepository jobRepository,
		@Qualifier("attractionSyncStep") Step attractionSyncStep,
		@Qualifier("attractionArticleStep") Step attractionArticleStep,
		@Qualifier("attractionArticleRelinkStep") Step attractionArticleRelinkStep) {
		return new JobBuilder("attractionArticleJob", jobRepository)
			.start(attractionSyncStep)
			.next(attractionArticleStep)
			.next(attractionArticleRelinkStep)
			.build();
	}
}
