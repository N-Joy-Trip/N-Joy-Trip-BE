package com.njoytrip.adapter.integration.batch.embedding;

import java.time.Duration;
import java.util.Map;

import javax.sql.DataSource;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.database.JdbcPagingItemReader;
import org.springframework.batch.infrastructure.item.database.Order;
import org.springframework.batch.infrastructure.item.database.builder.JdbcPagingItemReaderBuilder;
import org.springframework.batch.infrastructure.support.transaction.ResourcelessTransactionManager;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.web.client.RestClient;

import com.njoytrip.adapter.integration.search.AttractionVectorIndex;
import com.njoytrip.adapter.integration.search.AttractionVectorIndex.Engine;

import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@Profile({"local", "prod"})
@ConditionalOnProperty(name = {"attraction.embedding.enabled", "attraction.search.enabled"}, havingValue = "true")
class AttractionEmbeddingJobConfig {

	private static final int BATCH_SIZE = 16;

	@Bean
	Job attractionEmbeddingJob(JobRepository jobRepository, @Qualifier("attractionEmbeddingStep") Step embeddingStep) {
		return new JobBuilder("attractionEmbeddingJob", jobRepository).start(embeddingStep).build();
	}

	@Bean
	Step attractionEmbeddingStep(JobRepository jobRepository,
		JdbcPagingItemReader<AttractionEmbeddingSource> attractionEmbeddingReader, AttractionVectorWriter attractionVectorWriter) {
		var transactionManager = new ResourcelessTransactionManager();
		transactionManager.setTransactionSynchronization(AbstractPlatformTransactionManager.SYNCHRONIZATION_NEVER);
		return new StepBuilder("attractionEmbeddingStep", jobRepository)
			.<AttractionEmbeddingSource, AttractionEmbeddingSource>chunk(BATCH_SIZE)
			.reader(attractionEmbeddingReader)
			.writer(attractionVectorWriter)
			.listener(attractionVectorWriter)
			.transactionManager(transactionManager)
			.build();
	}

	@Bean
	@StepScope
	JdbcPagingItemReader<AttractionEmbeddingSource> attractionEmbeddingReader(DataSource dataSource,
		@Value("${attraction.embedding.max-items:2147483647}") int maxItems) throws Exception {
		return new JdbcPagingItemReaderBuilder<AttractionEmbeddingSource>()
			.name("attractionEmbeddingReader")
			.dataSource(dataSource)
			.selectClause("id, name, description, type, address")
			.fromClause("attraction")
			.whereClause("type <> 'FESTIVAL' AND NULLIF(TRIM(description), '') IS NOT NULL")
			.sortKeys(Map.of("id", Order.ASCENDING))
			.pageSize(BATCH_SIZE)
			.maxItemCount(maxItems)
			.rowMapper((row, number) -> new AttractionEmbeddingSource(row.getLong("id"), row.getString("name"),
				row.getString("description"), row.getString("type"), row.getString("address")))
			.build();
	}

	@Bean
	@Profile("local")
	EmbeddingModel attractionEmbeddingModel(@Value("${attraction.embedding.ollama-url}") String url) {
		var requestFactory = new SimpleClientHttpRequestFactory();
		requestFactory.setConnectTimeout(Duration.ofSeconds(3));
		requestFactory.setReadTimeout(Duration.ofMinutes(2));
		var ollama = OllamaApi.builder().baseUrl(url)
			.restClientBuilder(RestClient.builder().requestFactory(requestFactory)).build();
		return OllamaEmbeddingModel.builder().ollamaApi(ollama)
			.options(OllamaEmbeddingOptions.builder().model(AttractionVectorIndex.MODEL).truncate(false).build())
			.build();
	}

	@Bean
	@Profile("local")
	AttractionVectorIndex attractionVectorIndex(@Value("${attraction.embedding.engine:ELASTICSEARCH}") Engine engine,
		@Qualifier("attractionEmbeddingModel") EmbeddingModel embeddingModel,
		@Qualifier("attractionSearchClient") RestClient searchClient,
		@Qualifier("attractionIndexClient") RestClient indexClient, JsonMapper jsonMapper) {
		return new AttractionVectorIndex(engine, embeddingModel, searchClient, indexClient, jsonMapper);
	}

	@Bean
	AttractionVectorWriter attractionVectorWriter(@Qualifier("attractionEmbeddingModel") EmbeddingModel embeddingModel,
		AttractionVectorIndex attractionVectorIndex) {
		return new AttractionVectorWriter(embeddingModel, attractionVectorIndex);
	}
}
