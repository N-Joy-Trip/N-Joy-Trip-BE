package com.njoytrip.domain.attraction;

import static com.njoytrip.domain.attraction.VisitAvailability.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class OperatingHoursTest {

	private static final LocalDate MONDAY = LocalDate.of(2026, 12, 21);
	private static final LocalDate SATURDAY = MONDAY.plusDays(5);
	private static final String ALWAYS = "연중무휴";

	@ParameterizedTest
	@CsvSource({
		"09:00,18:00,AVAILABLE",
		"08:59,09:30,OUTSIDE_OPERATING_HOURS",
		"17:30,18:01,OUTSIDE_OPERATING_HOURS",
		"18:00,09:00,INVALID_TIME",
		"12:00,12:00,INVALID_TIME"
	})
	void validatesTheWholeVisit(String start, String end, VisitAvailability expected) {
		assertThat(validate("09:00~18:00", ALWAYS, MONDAY, start, end)).isEqualTo(expected);
	}

	@Test
	void rejectsMissingVisitDateOrTime() {
		var info = new OperatingInfo(null, "09:00~18:00", ALWAYS, null);
		var morning = LocalTime.of(9, 0);
		var noon = LocalTime.NOON;
		assertThat(OperatingInfo.verifyVisit(info, null, morning, noon)).isEqualTo(INVALID_TIME);
		assertThat(OperatingInfo.verifyVisit(info, MONDAY, null, noon)).isEqualTo(INVALID_TIME);
		assertThat(OperatingInfo.verifyVisit(info, MONDAY, morning, null)).isEqualTo(INVALID_TIME);
		assertThat(OperatingInfo.verifyVisit(null, MONDAY, morning, noon)).isEqualTo(NEEDS_CONFIRMATION);
	}

	@ParameterizedTest
	@ValueSource(strings = {"매주 월요일", "월요일~화요일", "금~월요일", "토요일 / 매주 월요일", "12월 21일",
		"매주 월요일 / 설·추석 당일"})
	void rejectsKnownClosures(String closed) {
		assertThat(validate("상시 개방", closed, MONDAY, "10:00", "11:00")).isEqualTo(CLOSED_DAY);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"설·추석 연휴", "점포별로 상이함", "매주 월요일(공휴일이면 다음날)", "2,4주 일요일",
		"2월 30일", "매주"})
	void ambiguousClosuresRequireConfirmation(String closed) {
		assertThat(validate("상시 개방", closed, MONDAY, "10:00", "11:00")).isEqualTo(NEEDS_CONFIRMATION);
	}

	@Test
	void closureExceptionAppliesEvenWhenSeparatedFromTheWeekday() {
		assertThat(validate("상시 개방", "매주 월요일 / 공휴일인 경우 다음날", MONDAY, "10:00", "11:00"))
			.isEqualTo(NEEDS_CONFIRMATION);
		assertThat(validate("상시 개방", "/", MONDAY, "10:00", "11:00")).isEqualTo(NEEDS_CONFIRMATION);
	}

	@Test
	void handlesFixedDateAndWeekdaySchedules() {
		String hours = "- 월요일~금요일 09:30~18:00<br />- 주말 11:00-16:30";
		assertThat(validate(hours, "1월 1일", MONDAY, "09:30", "10:30")).isEqualTo(AVAILABLE);
		assertThat(validate(hours, "매주 월요일", SATURDAY, "10:00", "11:30")).isEqualTo(OUTSIDE_OPERATING_HOURS);
		assertThat(validate(hours, "매주 월요일", SATURDAY, "11:00", "16:30")).isEqualTo(AVAILABLE);
		assertThat(validate("평일 09:00~18:00", ALWAYS, SATURDAY, "11:00", "13:00")).isEqualTo(NEEDS_CONFIRMATION);
	}

	@Test
	void neverCombinesSeparateOpeningWindows() {
		assertThat(validate("09:00~12:00 / 13:00~18:00", ALWAYS, MONDAY, "11:30", "13:30"))
			.isEqualTo(OUTSIDE_OPERATING_HOURS);
		assertThat(validate("09:00~12:00 / 12:00~18:00", ALWAYS, MONDAY, "11:30", "13:30"))
			.isEqualTo(OUTSIDE_OPERATING_HOURS);
		assertThat(validate("09:00~12:00 / 13:00~18:00", ALWAYS, MONDAY, "13:00", "18:00"))
			.isEqualTo(AVAILABLE);
	}

	@ParameterizedTest
	@CsvSource({
		"11:00,12:00,AVAILABLE",
		"12:00,12:01,BREAK_TIME",
		"11:00,14:00,BREAK_TIME",
		"13:00,14:00,AVAILABLE",
		"11:00,12:00:00.001,BREAK_TIME"
	})
	void checksBreakCollisionAtTheBoundaries(String start, String end, VisitAvailability expected) {
		assertThat(validate("10:00~18:00 (휴게시간 12:00~13:00)", ALWAYS, MONDAY, start, end))
			.isEqualTo(expected);
	}

	@Test
	void handlesBreaksOnSeparateLinesAndByWeekday() {
		assertThat(validate("상시 개방\n브레이크타임 15:00~17:00", ALWAYS, MONDAY, "16:00", "17:30"))
			.isEqualTo(BREAK_TIME);
		String hours = "평일 10:00~18:00\n주말 10:00~18:00 (휴게시간 12:00~13:00)";
		assertThat(validate(hours, ALWAYS, MONDAY, "12:00", "13:00")).isEqualTo(AVAILABLE);
		assertThat(validate(hours, ALWAYS, SATURDAY, "12:00", "13:00")).isEqualTo(BREAK_TIME);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"체크인 15:00\n체크아웃 11:00", "09:00~18:00 (입장 마감 17:30)",
		"10:00~18:00 (휴게시간 전화문의)", "09:00~24:30", "21:00~02:00", "하절기 09:00~18:00",
		"평일/공휴일 09:00~18:00", "평일 10:00~18:00\n주말 운영시간 별도 공지"})
	void ambiguousHoursRequireConfirmation(String hours) {
		assertThat(validate(hours, ALWAYS, MONDAY, "10:00", "11:00")).isEqualTo(NEEDS_CONFIRMATION);
	}

	@Test
	void requiresConfirmationForSeasonalOperatingPeriods() {
		var seasonal = new OperatingInfo(null, "09:00~18:00", ALWAYS, null, "4월~11월",
			null, null, null, null, null, null);
		var fullYear = new OperatingInfo(null, "09:00~24:00", ALWAYS, null, "봄, 여름, 가을, 겨울",
			null, null, null, null, null, null);

		assertThat(OperatingInfo.verifyVisit(seasonal, MONDAY, LocalTime.NOON, LocalTime.of(13, 0)))
			.isEqualTo(NEEDS_CONFIRMATION);
		assertThat(OperatingInfo.verifyVisit(fullYear, MONDAY, LocalTime.of(23, 0), LocalTime.MAX))
			.isEqualTo(AVAILABLE);
	}

	@Test
	void onlyAvailableResultCanBeScheduledAutomatically() {
		for (var result : VisitAvailability.values()) {
			assertThat(result.canSchedule()).isEqualTo(result == AVAILABLE);
		}
	}

	private static VisitAvailability validate(String hours, String closed, LocalDate date, String from, String until) {
		return OperatingInfo.verifyVisit(new OperatingInfo(null, hours, closed, null), date,
			LocalTime.parse(from), LocalTime.parse(until));
	}
}
