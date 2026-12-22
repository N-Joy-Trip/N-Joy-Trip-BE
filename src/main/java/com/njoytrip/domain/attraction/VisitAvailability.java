package com.njoytrip.domain.attraction;

public enum VisitAvailability {
	AVAILABLE,
	INVALID_TIME,
	CLOSED_DAY,
	OUTSIDE_OPERATING_HOURS,
	BREAK_TIME,
	NEEDS_CONFIRMATION;

	public boolean canSchedule() {
		return this == AVAILABLE;
	}
}
