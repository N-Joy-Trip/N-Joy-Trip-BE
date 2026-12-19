package com.njoytrip.adapter.integration.article;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;

@SpringBootTest
@Import(NJoyTripTestConfiguration.class)
class AttractionArticleBatchTest {

	@Autowired
	AttractionRepository attractions;

	@Autowired
	JobOperator jobOperator;

	@Autowired
	Job attractionArticleJob;
	private final List<Attraction> saved = new ArrayList<>();

	@AfterEach
	void cleanUp() {
		saved.forEach(attractions::delete);
	}

	@Test
	void readsAllAttractionsInChunks() throws Exception {
		saved.add(attractions.save(attraction("첫째")));
		saved.add(attractions.save(attraction("둘째")));
		saved.add(attractions.save(attraction("셋째")));

		var parameters = new JobParametersBuilder()
			.addString("runId", UUID.randomUUID().toString())
			.toJobParameters();
		var execution = jobOperator.start(attractionArticleJob, parameters);

		assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
		assertThat(execution.getStepExecutions()).singleElement().satisfies(step -> {
			assertThat(step.getReadCount()).isEqualTo(3);
			assertThat(step.getWriteCount()).isEqualTo(3);
		});
	}

	private Attraction attraction(String name) {
		return Attraction.create(null, name, null, null, AttractionType.TOURIST_SPOT,
			new Coordinate(37.5, 127.0), "서울", new OperatingInfo(null, null, null, null));
	}
}
