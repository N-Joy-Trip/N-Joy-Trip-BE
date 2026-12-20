package com.njoytrip.adapter.integration.article;

import java.util.HashSet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.ItemReader;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import com.njoytrip.application.attraction.required.ArticleRepository;
import com.njoytrip.application.attraction.required.AttractionArticleRepository;
import com.njoytrip.application.attraction.required.AttractionRepository;

@Configuration
@EnableConfigurationProperties(TravelArticleProperties.class)
public class AttractionArticleBatchConfig {

	@Bean
	Job attractionArticleJob(JobRepository jobRepository, Step attractionArticleStep) {
		return new JobBuilder("attractionArticleJob", jobRepository).start(attractionArticleStep).build();
	}

	@Bean
	Step attractionArticleStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
		ItemReader<TravelArticle> attractionArticleReader, AttractionArticleWriter attractionArticleWriter,
		@Value("${attraction.article.batch-size}") int batchSize) {
		return new StepBuilder("attractionArticleStep", jobRepository)
			.<TravelArticle, TravelArticle>chunk(batchSize)
			.reader(attractionArticleReader)
			.writer(attractionArticleWriter)
			.transactionManager(transactionManager)
			.build();
	}

	@Bean
	@StepScope
	ItemReader<TravelArticle> attractionArticleReader(TravelArticleClient client, ArticleRepository articles,
		@Value("${attraction.article.request-delay-ms:100}") long delayMillis) {
		var known = new HashSet<>(articles.findAllCotIds());
		var remaining = client.listCotIds().stream().filter(id -> !known.contains(id)).iterator();
		return () -> {
			if (!remaining.hasNext()) {
				return null;
			}
			Thread.sleep(delayMillis);
			return client.fetch(remaining.next());
		};
	}

	@Bean
	@StepScope
	AttractionArticleWriter attractionArticleWriter(ArticleRepository articles,
		AttractionArticleRepository links, AttractionRepository attractions) {
		return new AttractionArticleWriter(articles, links, attractions);
	}
}
