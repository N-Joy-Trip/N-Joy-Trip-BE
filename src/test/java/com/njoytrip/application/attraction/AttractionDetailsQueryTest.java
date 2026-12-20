package com.njoytrip.application.attraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.njoytrip.application.attraction.required.AttractionArticleRepository;
import com.njoytrip.application.attraction.required.AttractionDetailsSource;
import com.njoytrip.application.attraction.required.AttractionDetailsSource.OperatingDetails;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;

class AttractionDetailsQueryTest {

	private final AttractionDetailsSource source = mock(AttractionDetailsSource.class);
	private final AttractionQueryService service = new AttractionQueryService(
		mock(AttractionRepository.class), mock(AttractionArticleRepository.class), source);

	@Test
	void usesCompleteStoredDetails() {
		var operatingInfo = new OperatingInfo("02-1234-5678", "09:00–18:00", "월요일", false);
		var attraction = attraction("123", "직접 등록한 소개", operatingInfo, AttractionType.TOURIST_SPOT);

		assertThat(service.findDetails(attraction)).isEqualTo(new AttractionDetails("직접 등록한 소개", operatingInfo));
		then(source).shouldHaveNoInteractions();
	}

	@Test
	void fillsOnlyMissingFields() {
		var stored = new OperatingInfo("02-1234-5678", "", null, false);
		var attraction = attraction("123", null, stored, AttractionType.LEISURE_SPORTS);
		var external = new OperatingInfo("02-0000-0000", "09:00–18:00", "월요일", true);
		var facts = List.of(new AttractionDetails.Fact("이용요금", "무료"));
		given(source.findOverview("123")).willReturn(Optional.of("TourAPI 소개"));
		given(source.findOperatingInfo("123", AttractionType.LEISURE_SPORTS))
			.willReturn(Optional.of(new OperatingDetails(external, facts)));

		assertThat(service.findDetails(attraction)).isEqualTo(new AttractionDetails("TourAPI 소개",
			new OperatingInfo("02-1234-5678", "09:00–18:00", "월요일", false), facts));
	}

	@Test
	void usesExternalOperatingInfoWhenStoredFieldsAreEmpty() {
		var attraction = mock(Attraction.class);
		given(attraction.getContentId()).willReturn("321");
		given(attraction.getType()).willReturn(AttractionType.FESTIVAL);
		var external = new OperatingInfo(null, "12:00", null, null);
		given(source.findOperatingInfo("321", AttractionType.FESTIVAL))
			.willReturn(Optional.of(new OperatingDetails(external, List.of())));

		assertThat(service.findDetails(attraction)).isEqualTo(new AttractionDetails(null, external));
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = "manual")
	void skipsTourApiForLocalPlaces(String contentId) {
		var info = new OperatingInfo(null, null, null, null);
		assertThat(service.findDetails(attraction(contentId, null, info, AttractionType.TOURIST_SPOT)))
			.isEqualTo(new AttractionDetails(null, info));
		then(source).shouldHaveNoInteractions();
	}

	private Attraction attraction(String contentId, String description, OperatingInfo info, AttractionType type) {
		return Attraction.create(contentId, "테스트 장소", description, null, type,
			new Coordinate(37.0, 127.0), "서울 종로구", info);
	}
}
