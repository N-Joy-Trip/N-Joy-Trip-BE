package com.njoytrip.adapter.webapi.attraction.dto.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.njoytrip.application.attraction.provider.AttractionSearch.Area;
import com.njoytrip.application.common.BusinessException;

class AttractionSearchRequestTest {

	@Test
	void defaults() {
		var criteria = request(null, null, null, null, null, null).toCriteria();

		assertThat(criteria.query()).isEmpty();
		assertThat(criteria.size()).isEqualTo(20);
		assertThat(criteria.area()).isNull();
	}

	@Test
	void viewport() {
		var request = new AttractionSearchRequest(" 서울숲 ", null, 38d, 37d, 128d, 127d,
			37.5, 127.5, "1,20", 10);

		var criteria = request.toCriteria();

		assertThat(criteria.query()).isEqualTo("서울숲");
		assertThat(criteria.size()).isEqualTo(10);
		assertThat(criteria.area()).isEqualTo(new Area(38, 37, 128, 127, 37.5, 127.5));
		assertThat(criteria.cursor()).isEqualTo("1,20");
	}

	@ParameterizedTest
	@MethodSource("invalidScopes")
	void rejectsInvalidScope(AttractionSearchRequest request) {
		assertThatThrownBy(request::toCriteria).isInstanceOf(BusinessException.class);
	}

	private static Stream<AttractionSearchRequest> invalidScopes() {
		return Stream.of(
			request(91d, 37d, 128d, 127d, 37.5, 127.5),
			request(38d, -91d, 128d, 127d, 37.5, 127.5),
			request(38d, 37d, 181d, 127d, 37.5, 127.5),
			request(38d, 37d, 128d, null, 37.5, 127.5),
			request(37d, 38d, 128d, 127d, 37.5, 127.5),
			request(38d, 37d, 127d, 128d, 37.5, 127.5),
			request(38d, 37d, 128d, 127d, Double.NaN, 127.5),
			request(38d, 37d, 128d, 127d, 37.5, 128.1),
			request(38d, 37d, 128d, 127d, null, null),
			request(null, null, null, null, 37.5, 127.5)
		);
	}

	private static AttractionSearchRequest request(Double north, Double south, Double east, Double west,
		Double latitude, Double longitude) {
		return new AttractionSearchRequest(null, null, north, south, east, west, latitude, longitude, null, null);
	}
}
