package com.njoytrip.domain.attraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.njoytrip.domain.common.DomainException;

class CoordinateTest {

	@Test
	void acceptsBoundaryValues() {
		assertThat(new Coordinate(-90.0, -180.0).latitude()).isEqualTo(-90.0);
		assertThat(new Coordinate(90.0, 180.0).longitude()).isEqualTo(180.0);
	}

	@Test
	void requiresBothValues() {
		assertThatThrownBy(() -> new Coordinate(null, 0.0)).isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> new Coordinate(0.0, null)).isInstanceOf(NullPointerException.class);
	}

	@ParameterizedTest
	@MethodSource("invalidCoordinates")
	void rejectsInvalidValues(Double latitude, Double longitude) {
		assertThatThrownBy(() -> new Coordinate(latitude, longitude))
			.isInstanceOfSatisfying(DomainException.class, exception -> assertThat(exception.getErrorCode())
				.isEqualTo(AttractionDomainErrorCode.COORDINATE_INVALID));
	}

	private static Stream<Arguments> invalidCoordinates() {
		return Stream.of(
			Arguments.of(Double.NaN, 0.0), Arguments.of(0.0, Double.POSITIVE_INFINITY),
			Arguments.of(-90.1, 0.0), Arguments.of(90.1, 0.0),
			Arguments.of(0.0, -180.1), Arguments.of(0.0, 180.1)
		);
	}
}
