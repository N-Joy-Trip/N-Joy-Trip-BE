package com.njoytrip.application.attraction;

import static com.njoytrip.domain.attraction.VisitAvailability.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.attraction.provider.OperatingHoursNormalizer;
import com.njoytrip.application.attraction.provider.OperatingHoursNormalizer.Hours;
import com.njoytrip.domain.attraction.OperatingInfo;

class OperatingInfoAssessmentTest {

	private static final LocalDate DATE = LocalDate.of(2026, 12, 23);
	private static final LocalTime START = LocalTime.of(14, 0);
	private static final LocalTime END = LocalTime.of(15, 0);
	private final OperatingHoursNormalizer model = mock(OperatingHoursNormalizer.class);
	private final OperatingInfoAssessment assessment = new OperatingInfoAssessment(Optional.of(model));

	@Test
	void keepsConditionalHoursUnconfirmedEvenIfModelOmitsTheNotes() {
		String raw = "13:00~21:00 (마지막 주문 20:20, 17:00~18:00 브레이크 타임, 명절 휴무)";
		given(model.normalize(raw)).willReturn(new Hours(LocalTime.of(13, 0), LocalTime.of(21, 0), List.of()));
		var info = new OperatingInfo(null, raw, "연중무휴", null);
		assertThat(assessment.assess(info, DATE, START, END)).isEqualTo(NEEDS_CONFIRMATION);
		assertThat(assessment.verifyCached(info, DATE, START, END)).isEqualTo(NEEDS_CONFIRMATION);
		verify(model).normalize(raw);
	}

	@Test
	void checksExtractedTimesAgainstSourceAndDoesNotCallModelOnApproval() {
		String raw = "오픈 13:00 / 마감 21:00";
		var info = new OperatingInfo(null, raw, "연중무휴", null);
		given(model.normalize(raw)).willReturn(new Hours(LocalTime.of(13, 0), LocalTime.of(21, 0), List.of()));
		assertThat(assessment.verifyCached(info, DATE, START, END)).isEqualTo(NEEDS_CONFIRMATION);
		verifyNoInteractions(model);
		assertThat(assessment.assess(info, DATE, START, END)).isEqualTo(AVAILABLE);
		assertThat(assessment.verifyCached(info, DATE, START, END)).isEqualTo(AVAILABLE);
		var updated = new OperatingInfo(null, "오픈 16:00 / 마감 21:00", "연중무휴", null);
		assertThat(assessment.verifyCached(updated, DATE, START, END)).isEqualTo(NEEDS_CONFIRMATION);
		assertThat(assessment.verifyCached(new OperatingInfo(null, raw, "매주 수요일", null), DATE, START, END))
			.isEqualTo(CLOSED_DAY);
		verify(model).normalize(raw);
		verifyNoMoreInteractions(model);
	}

	@Test
	void knownHoursAndModelFailuresKeepTheirExistingSemantics() {
		assertThat(assessment.assess(new OperatingInfo(null, "13:00~21:00", "연중무휴", null), DATE, START, END))
			.isEqualTo(AVAILABLE);
		verifyNoInteractions(model);
		String raw = "시설에 문의";
		given(model.normalize(raw)).willThrow(new IllegalStateException("timeout"));
		assertThat(assessment.assess(new OperatingInfo(null, raw, "연중무휴", null), DATE, START, END))
			.isEqualTo(NEEDS_CONFIRMATION);
	}
}
