package com.njoytrip.domain.attraction;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record OperatingInfo(
	@Column(length = 100) String phoneNumber,

	@Column(name = "operating_hours", length = 500) String operatingHours,

	@Column(length = 500) String closedDays,

	Boolean parkingAvailable
) {
}
