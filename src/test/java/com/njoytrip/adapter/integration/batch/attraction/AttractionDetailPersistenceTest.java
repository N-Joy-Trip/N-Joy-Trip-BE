package com.njoytrip.adapter.integration.batch.attraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.application.attraction.AttractionDetailSync;
import com.njoytrip.application.attraction.provider.AttractionFinder;
import com.njoytrip.application.attraction.required.AttractionDetailsSourceException;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;

@SpringBootTest(properties = "attraction.detail.batch-size=1")
@Import(NJoyTripTestConfiguration.class)
class AttractionDetailPersistenceTest {

	@Autowired
	private AttractionFinder finder;

	@Autowired
	private AttractionRepository attractions;

	@Autowired
	private AttractionDetailSync detailSync;

	@Autowired
	@Qualifier("attractionSyncStep")
	private Step syncStep;

	@Autowired
	private JobOperator jobOperator;

	@Autowired
	private JobRepository jobRepository;

	@MockitoBean
	private AttractionApiClient source;

	@Test
	void leavesFailedDetailsPending() throws Exception {
		var attraction = attractions.save(attraction("987654321"));
		var manual = attractions.save(attraction("manual"));
		var limit = PageRequest.ofSize(10);
		given(source.findOverview("987654321")).willThrow(new AttractionDetailsSourceException("HTTP 429"));

		try {
			runSyncStep(attraction);

			assertThat(finder.findById(attraction.getId()).getDetailsSyncedAt()).isNull();
			assertThat(attractions.findPendingDetails(limit)).extracting(Attraction::getId)
				.contains(attraction.getId()).doesNotContain(manual.getId());
			then(source).should(never()).findOperatingInfo("987654321", AttractionType.TOURIST_SPOT);
		} finally {
			attractions.delete(attraction);
			attractions.delete(manual);
		}
	}

	@Test
	void skipsDetailsCheckedSuccessfullyEvenWhenBlank() {
		var attraction = attractions.save(attraction("987654322"));
		given(source.findOverview("987654322")).willReturn(Optional.empty());
		given(source.findOperatingInfo("987654322", AttractionType.TOURIST_SPOT)).willReturn(Optional.empty());

		try {
			detailSync.sync(attraction);

			assertThat(finder.findById(attraction.getId()).getDetailsSyncedAt()).isNotNull();
			assertThat(attractions.findPendingDetails(PageRequest.ofSize(10))).extracting(Attraction::getId)
				.doesNotContain(attraction.getId());
		} finally {
			attractions.delete(attraction);
		}
	}

	@Test
	void syncStepFillsMissingDetails() throws Exception {
		var attraction = attractions.save(attraction("987654323"));
		given(source.findOverview("987654323")).willReturn(Optional.of("강변 산책길"));
		given(source.findOperatingInfo("987654323", AttractionType.TOURIST_SPOT))
			.willReturn(Optional.of(new OperatingInfo(null, "09:00", null, true, null, null, "무료", null, null, null, null)));

		try {
			runSyncStep(attraction);
			var stored = finder.findById(attraction.getId());
			assertThat(stored.getDescription()).isEqualTo("강변 산책길");
			assertThat(stored.getOperatingInfo().operatingHours()).isEqualTo("09:00");
			assertThat(stored.getDetailsSyncedAt()).isNotNull();
			assertThat(stored.getOperatingInfo().usageFee()).isEqualTo("무료");
		} finally {
			attractions.delete(attraction);
		}
	}

	private void runSyncStep(Attraction attraction) throws Exception {
		given(source.isConfigured()).willReturn(true);
		var job = new JobBuilder("attractionSyncStepTest", jobRepository).start(syncStep).build();
		var parameters = new JobParametersBuilder().addLong("attractionId", attraction.getId()).toJobParameters();
		assertThat(jobOperator.start(job, parameters).getStatus()).isEqualTo(BatchStatus.COMPLETED);
	}

	private Attraction attraction(String contentId) {
		return Attraction.create(contentId, "상세 보충 테스트", null, null, AttractionType.TOURIST_SPOT,
			new Coordinate(37.5, 127.0), "서울", new OperatingInfo(null, null, null, null));
	}

}
