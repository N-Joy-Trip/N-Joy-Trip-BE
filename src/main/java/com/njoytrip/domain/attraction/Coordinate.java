package com.njoytrip.domain.attraction;

import static java.util.Objects.*;

import com.njoytrip.domain.common.DomainException;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record Coordinate(
	@Column(nullable = false) Double latitude,
	@Column(nullable = false) Double longitude
) {

	public Coordinate {
		requireNonNull(latitude);
		requireNonNull(longitude);

		if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
			|| latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
			throw new DomainException(AttractionDomainErrorCode.COORDINATE_INVALID);
		}
	}
}
