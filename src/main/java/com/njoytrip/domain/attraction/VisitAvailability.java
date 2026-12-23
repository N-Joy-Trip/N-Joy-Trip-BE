package com.njoytrip.domain.attraction;

public enum VisitAvailability {
	AVAILABLE,
	INVALID_TIME,
	CLOSED_DAY,
	OUTSIDE_OPERATING_HOURS,
	BREAK_TIME,
	NEEDS_CONFIRMATION;

	public String operatingWarning(String name) {
		return switch (this) {
			case CLOSED_DAY -> name + "은(는) 해당 날짜에 휴무예요.";
			case OUTSIDE_OPERATING_HOURS -> name + "의 방문 시간이 운영시간을 벗어나요.";
			case BREAK_TIME -> name + "의 방문 시간이 휴게시간과 겹쳐요.";
			case NEEDS_CONFIRMATION -> name + " · 해당 날짜에 방문 가능 여부는 확인이 필요합니다.";
			case AVAILABLE, INVALID_TIME -> throw new IllegalStateException("운영정보 경고 대상이 아닙니다.");
		};
	}

	public boolean canSchedule() {
		return this == AVAILABLE;
	}
}
