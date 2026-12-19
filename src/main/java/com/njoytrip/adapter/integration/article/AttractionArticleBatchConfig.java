package com.njoytrip.adapter.integration.article;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.database.JpaPagingItemReader;
import org.springframework.batch.infrastructure.item.database.builder.JpaPagingItemReaderBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import com.njoytrip.domain.attraction.Attraction;

import jakarta.persistence.EntityManagerFactory;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Configuration
public class AttractionArticleBatchConfig {

	@Bean
	Job attractionArticleJob(JobRepository jobRepository, Step attractionArticleStep) {
		return new JobBuilder("attractionArticleJob", jobRepository)
			.start(attractionArticleStep)
			.build();
	}

	@Bean
	Step attractionArticleStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
		JpaPagingItemReader<Attraction> attractionArticleReader,
		@Value("${attraction.article.batch-size}") int batchSize) {
		return new StepBuilder("attractionArticleStep", jobRepository)
			.<Attraction, Attraction>chunk(batchSize)
			.reader(attractionArticleReader)
			.writer(chunk -> log.info("기사 수집 대상 관광지 {}건 조회", chunk.size()))
			.transactionManager(transactionManager)
			.build();
	}

	@Bean
	JpaPagingItemReader<Attraction> attractionArticleReader(EntityManagerFactory entityManagerFactory,
		@Value("${attraction.article.batch-size}") int batchSize) {
		return new JpaPagingItemReaderBuilder<Attraction>()
			.name("attractionArticleReader")
			.entityManagerFactory(entityManagerFactory)
			.queryString("select attraction from Attraction attraction order by attraction.id")
			.pageSize(batchSize)
			.build();
	}
}
