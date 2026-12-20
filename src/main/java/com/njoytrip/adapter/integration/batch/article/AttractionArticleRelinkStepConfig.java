package com.njoytrip.adapter.integration.batch.article;

import java.util.List;

import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.data.RepositoryItemReader;
import org.springframework.batch.infrastructure.item.data.builder.RepositoryItemReaderBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.PlatformTransactionManager;

import com.njoytrip.application.attraction.required.ArticleRepository;
import com.njoytrip.domain.attraction.Article;

@Configuration(proxyBeanMethods = false)
class AttractionArticleRelinkStepConfig {

	@Bean
	Step attractionArticleRelinkStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
		RepositoryItemReader<Article> existingArticleReader, AttractionArticleMatcher matcher,
		@Value("${attraction.article.batch-size}") int batchSize) {
		return new StepBuilder("attractionArticleRelinkStep", jobRepository)
			.<Article, Article>chunk(batchSize)
			.reader(existingArticleReader)
			.writer(chunk -> {
				for (Article article : chunk) {
					matcher.link(article, List.of());
				}
			})
			.transactionManager(transactionManager)
			.build();
	}

	@Bean
	@StepScope
	RepositoryItemReader<Article> existingArticleReader(ArticleRepository articles,
		@Value("${attraction.article.batch-size}") int batchSize) {
		return new RepositoryItemReaderBuilder<Article>()
			.name("existingArticleReader")
			.repository(articles)
			.methodName("findAll")
			.pageSize(batchSize)
			.sort(Sort.by("id"))
			.build();
	}
}
