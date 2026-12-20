package com.njoytrip.adapter.webapi.attraction.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.njoytrip.adapter.webapi.attraction.dto.request.ArticleCreateRequest;
import com.njoytrip.adapter.webapi.attraction.dto.request.AttractionCreateRequest;
import com.njoytrip.adapter.webapi.attraction.dto.request.AttractionUpdateRequest;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.adapter.webapi.attraction.dto.response.AttractionResponse.Fact;

class AttractionMapperTest {

	@Test
	void mapsCreateRequestWithoutArticles() {
		AttractionCreateRequest request = new AttractionCreateRequest("123", "관광지", null, null,
			AttractionType.TOURIST_SPOT, 37.5, 127.0, "서울", null, null, null, null, null);

		assertThat(AttractionMapper.toAttraction(request).getContentId()).isEqualTo("123");
		assertThat(AttractionMapper.toArticles(request)).isEmpty();
	}

	@Test
	void mapsUpdateRequestWithImages() {
		AttractionUpdateRequest request = new AttractionUpdateRequest("관광지", "설명",
			"https://example.com/place.jpg", AttractionType.TOURIST_SPOT, 37.5, 127.0,
			"서울", "09:00", "월요일", "02-1234-5678", true,
			List.of(new ArticleCreateRequest("https://example.com/news", "기사",
				"https://example.com/news.jpg", null)));

		var attraction = AttractionMapper.toAttraction(request);
		var articles = AttractionMapper.toArticles(request);
		var response = AttractionMapper.toResponse(attraction, articles);

		assertThat(response.imageUrl()).isEqualTo("https://example.com/place.jpg");
		assertThat(response.articles()).singleElement()
			.extracting(article -> article.imageUrl()).isEqualTo("https://example.com/news.jpg");
	}

	@Test
	void mapsMissingOperatingInfo() {
		Attraction attraction = mock(Attraction.class);
		given(attraction.getCoordinate()).willReturn(new Coordinate(37.5, 127.0));

		var response = AttractionMapper.toResponse(attraction, List.of());

		assertThat(response.operatingHours()).isNull();
		assertThat(response.parkingAvailable()).isNull();
	}

	@Test
	void mapsStoredOperatingFacts() {
		var info = new OperatingInfo("02-1234-5678", "12:00", null, false,
			null, null, "무료", null, "2026.12.20", "2026.12.21", "시청");
		var attraction = Attraction.create("123", "서울 축제", "직접 등록한 소개", null, AttractionType.FESTIVAL,
			new Coordinate(37.0, 127.0), "서울 종로구", info);

		var details = AttractionMapper.toResponse(attraction, List.of());

		assertThat(details.description()).isEqualTo("직접 등록한 소개");
		assertThat(details.operatingHours()).isEqualTo("12:00");
		assertThat(details.operatingFacts()).containsExactly(new Fact("행사 기간", "2026.12.20 ~ 2026.12.21"),
			new Fact("행사 장소", "시청"), new Fact("이용요금", "무료"));
	}
}
