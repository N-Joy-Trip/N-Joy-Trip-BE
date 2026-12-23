package com.njoytrip.application.attraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.application.attraction.required.AttractionSearchIndex;
import com.njoytrip.application.attraction.required.AttractionVectorSearchIndex;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;

class AttractionCandidateFinderTest {

	private final AttractionSearchIndex keywordIndex = mock(AttractionSearchIndex.class);
	private final AttractionVectorSearchIndex vectorIndex = mock(AttractionVectorSearchIndex.class);
	private final AttractionRepository repository = mock(AttractionRepository.class);
	private final AttractionCandidateFinder finder =
		new AttractionCandidateQueryService(keywordIndex, Optional.of(vectorIndex), repository);

	@Test
	void combinesRanksAndReadsCurrentDetailsOnce() {
		var criteria = new Criteria("비 오는 날 갈 곳", "속초", AttractionType.CULTURAL_FACILITY, 3);
		var first = attraction(1, "강원특별자치도 속초시", AttractionType.CULTURAL_FACILITY);
		var shared = attraction(2, "강원특별자치도 속초시", AttractionType.CULTURAL_FACILITY);
		var wrongRegion = attraction(3, "강원특별자치도 강릉시", AttractionType.CULTURAL_FACILITY);
		var wrongType = attraction(4, "강원특별자치도 속초시", AttractionType.SHOPPING);
		given(keywordIndex.findCandidateIds(criteria, 20)).willReturn(List.of(1L, 2L, 4L));
		given(vectorIndex.findCandidateIds(criteria, 20)).willReturn(List.of(2L, 3L, 5L));
		given(repository.findAllByIdIn(anyCollection())).willReturn(List.of(wrongRegion, first, wrongType, shared));

		var candidates = finder.findCandidates(criteria);

		assertThat(candidates).containsExactly(shared, first);
		assertThat(candidates.getFirst().getOperatingInfo().operatingHours()).isEqualTo("09:00~17:00");
		then(repository).should().findAllByIdIn(Set.of(1L, 2L, 3L, 4L, 5L));
	}

	@Test
	void prioritizesVectorCandidatesForSemanticRecommendations() {
		var criteria = new Criteria("비 오는 날 아이랑", "속초", null, 2, false, Ranking.SEMANTIC);
		var lexical = attraction(1, "속초시", AttractionType.TOURIST_SPOT);
		var semantic = attraction(2, "속초시", AttractionType.CULTURAL_FACILITY);
		given(keywordIndex.findCandidateIds(criteria, 20)).willReturn(List.of(1L));
		given(vectorIndex.findCandidateIds(criteria, 20)).willReturn(List.of(2L));
		given(repository.findAllByIdIn(anyCollection())).willReturn(List.of(lexical, semantic));

		assertThat(finder.findCandidates(criteria)).containsExactly(semantic, lexical);
	}

	@Test
	void usesKeywordIndexOnlyForNamedPlaceLookup() {
		var criteria = new Criteria("서울숲", "서울", null, 2, false, Ranking.PLACE_NAME);
		var exact = attraction(1, "서울 성동구", AttractionType.TOURIST_SPOT);
		given(keywordIndex.findCandidateIds(criteria, 20)).willReturn(List.of(1L));
		given(repository.findAllByIdIn(anyCollection())).willReturn(List.of(exact));

		assertThat(finder.findCandidates(criteria)).containsExactly(exact);
		then(vectorIndex).shouldHaveNoInteractions();
	}

	@Test
	void fallsBackToKeywordWhenVectorSearchFails() {
		var criteria = new Criteria("공능", "서울특별시 노원구", null, 5);
		var attraction = attraction(1, "서울특별시 노원구 화랑로", AttractionType.TOURIST_SPOT);
		given(keywordIndex.findCandidateIds(criteria, 20)).willReturn(List.of(1L));
		given(vectorIndex.findCandidateIds(criteria, 20)).willThrow(new AttractionVectorSearchIndex.Unavailable(new IOException()));
		given(repository.findAllByIdIn(anyCollection())).willReturn(List.of(attraction));

		assertThat(finder.findCandidates(criteria)).containsExactly(attraction);
	}

	@Test
	void returnsVectorResultsWithoutRegion() {
		var criteria = new Criteria("비 오는 날 갈 곳", null, null, 1);
		var attraction = attraction(1, "강원특별자치도 속초시", AttractionType.CULTURAL_FACILITY);
		given(keywordIndex.findCandidateIds(criteria, 20)).willReturn(List.of());
		given(vectorIndex.findCandidateIds(criteria, 20)).willReturn(List.of(1L));
		given(repository.findAllByIdIn(anyCollection())).willReturn(List.of(attraction));

		assertThat(finder.findCandidates(criteria)).containsExactly(attraction);
	}

	@Test
	void checksParkingFromCurrentDetailsBeforeLimitingResults() {
		var criteria = new Criteria("한식", "속초", AttractionType.RESTAURANT, 1, true);
		var no = attraction(1, "속초시", AttractionType.RESTAURANT);
		var unknown = attraction(2, "속초시", AttractionType.RESTAURANT);
		var yes = attraction(3, "속초시", AttractionType.RESTAURANT);
		ReflectionTestUtils.setField(unknown, "operatingInfo", new OperatingInfo(null, null, null, null));
		ReflectionTestUtils.setField(yes, "operatingInfo", new OperatingInfo(null, null, null, true));
		given(keywordIndex.findCandidateIds(criteria, 20)).willReturn(List.of(1L, 2L, 3L));
		given(repository.findAllByIdIn(anyCollection())).willReturn(List.of(no, unknown, yes));

		assertThat(finder.findCandidates(criteria)).containsExactly(yes);
		then(repository).should().findAllByIdIn(Set.of(1L, 2L, 3L));
	}

	@Test
	void skipsDatabaseWhenThereAreNoCandidates() {
		var criteria = new Criteria("공능", null, null, 5);
		given(keywordIndex.findCandidateIds(criteria, 20)).willReturn(List.of());
		given(vectorIndex.findCandidateIds(criteria, 20)).willReturn(List.of());

		assertThat(finder.findCandidates(criteria)).isEmpty();
		then(repository).shouldHaveNoInteractions();
	}

	@Test
	void resolvesLandmarkAndKeepsOnlyNearbyCafesEvenIfTheAddressLacksTheLandmarkName() {
		var criteria = new Criteria("분위기 좋은 카페", "경주", AttractionType.RESTAURANT, 10, false,
			Ranking.SEMANTIC, "황리단길", null, true);
		var anchor = attraction(10, "경상북도 경주시 포석로", AttractionType.TOURIST_SPOT);
		ReflectionTestUtils.setField(anchor, "name", "경주 황리단길");
		var cafe = attraction(11, "경상북도 경주시 첨성로", AttractionType.RESTAURANT);
		ReflectionTestUtils.setField(cafe, "name", "작은 카페");
		var restaurant = attraction(12, "경상북도 경주시 첨성로", AttractionType.RESTAURANT);
		var distantCafe = attraction(13, "경상북도 경주시 산업로", AttractionType.RESTAURANT);
		ReflectionTestUtils.setField(distantCafe, "description", "커피와 디저트");
		ReflectionTestUtils.setField(distantCafe, "coordinate", new Coordinate(37.55, 127.0));

		var lookup = new Criteria("황리단길", "경주", null, 10, false, Ranking.PLACE_NAME);
		var nearby = criteria.around(anchor.getCoordinate());
		given(keywordIndex.findCandidateIds(lookup, 30)).willReturn(List.of(10L));
		given(repository.findAllByIdIn(Set.of(10L))).willReturn(List.of(anchor));
		given(keywordIndex.findCandidateIds(nearby, 30)).willReturn(List.of(11L, 12L));
		given(repository.findIdsInsideBounds(anyDouble(), anyDouble(), anyDouble(), anyDouble())).willReturn(List.of(11L, 12L, 13L));
		given(vectorIndex.findCandidateIds(nearby, 30, List.of(11L, 12L, 13L))).willReturn(List.of(13L));
		given(repository.findAllByIdIn(Set.of(11L, 12L, 13L))).willReturn(List.of(cafe, restaurant, distantCafe));

		assertThat(finder.findNearby(criteria)).singleElement().satisfies(result -> {
			assertThat(result.attraction()).isEqualTo(cafe);
			assertThat(result.distanceKm()).isZero();
		});
	}

	@Test
	void asksForARecognizableLandmarkWhenThereIsNoMatch() {
		var criteria = new Criteria("카페", null, AttractionType.RESTAURANT, 10, false,
			Ranking.SEMANTIC, "이름 없는 골목", null, true);

		assertThatThrownBy(() -> finder.findCandidates(criteria))
			.isInstanceOf(AttractionCandidateFinder.NearbyPlaceUnavailable.class);
		then(vectorIndex).shouldHaveNoInteractions();
	}

	private Attraction attraction(long id, String address, AttractionType type) {
		var attraction = Attraction.create(null, "장소 " + id, "DB에 저장된 소개", null, type,
			new Coordinate(37.5, 127.0), address, new OperatingInfo(null, "09:00~17:00", null, false));
		ReflectionTestUtils.setField(attraction, "id", id);
		return attraction;
	}
}
