package com.njoytrip.adapter.integration.batch.attraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.njoytrip.adapter.integration.batch.article.TravelArticleClient;
import com.njoytrip.adapter.integration.batch.attraction.AttractionApiClient.TourAttraction;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.common.Image;

@SpringBootTest
class AttractionSyncBatchTest {

	@Autowired AttractionRepository attractionRepository;
	@Autowired JobOperator jobOperator;
	@Autowired Job attractionArticleJob;
	@MockitoBean AttractionApiClient attractionApiClient;
	@MockitoBean TravelArticleClient travelArticleClient;

	@AfterEach
	void cleanUp() {
		for (Attraction attraction : attractionRepository.findByContentIdIn(
			List.of("sync-existing", "sync-new", "sync-invalid"))) {
			attractionRepository.delete(attraction);
		}
	}

	@Test
	void updatesAndInsertsByContentIdWithoutDuplicates() throws Exception {
		Attraction existing = attractionRepository.save(Attraction.create(
			"sync-existing", "이전 이름", "직접 등록한 소개", new Image("https://example.com/kept.jpg"),
			AttractionType.TOURIST_SPOT, new Coordinate(37.5, 127.0), "이전 주소",
			new OperatingInfo(null, "09:00–18:00", null, null)));
		given(attractionApiClient.isConfigured()).willReturn(true);
		given(attractionApiClient.listAttractions(any())).willReturn(Map.of());
		given(attractionApiClient.listAttractions(TourContentType.TOURIST_SPOT)).willReturn(Map.of(
			"sync-existing", new TourAttraction("sync-existing", "새 이름", "경상북도 경주시", 35.8, 129.2, "", 12),
			"sync-new", new TourAttraction("sync-new", "새 관광지", "제주특별자치도 제주시", 33.5, 126.5,
				"https://example.com/new.jpg", 39),
			"sync-invalid", new TourAttraction("sync-invalid", "좌표 누락", "부산광역시", null, null, "", 12)));

		runBatch();
		Long newId = attractionRepository.findByContentId("sync-new").orElseThrow().getId();
		runBatch();

		Attraction updated = attractionRepository.findByContentId("sync-existing").orElseThrow();
		assertThat(updated.getId()).isEqualTo(existing.getId());
		assertThat(updated.getName()).isEqualTo("새 이름");
		assertThat(updated.getAddress()).isEqualTo("경상북도 경주시");
		assertThat(updated.getCoordinate()).isEqualTo(new Coordinate(35.8, 129.2));
		assertThat(updated.getDescription()).isEqualTo("직접 등록한 소개");
		assertThat(updated.getImage()).isEqualTo(new Image("https://example.com/kept.jpg"));
		assertThat(updated.getOperatingInfo().operatingHours()).isEqualTo("09:00–18:00");
		assertThat(attractionRepository.findByContentId("sync-new")).get()
			.satisfies(attraction -> {
				assertThat(attraction.getId()).isEqualTo(newId);
				assertThat(attraction.getImage()).isEqualTo(new Image("https://example.com/new.jpg"));
				assertThat(attraction.getType()).isEqualTo(AttractionType.RESTAURANT);
			});
		assertThat(attractionRepository.findByContentId("sync-invalid")).isEmpty();
	}

	private void runBatch() throws Exception {
		var params = new JobParametersBuilder().addString("runId", UUID.randomUUID().toString()).toJobParameters();
		assertThat(jobOperator.start(attractionArticleJob, params).getStatus()).isEqualTo(BatchStatus.COMPLETED);
	}
}
