package com.njoytrip.domain.trip;

import com.njoytrip.domain.common.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

public class TripTest {
    @Test
    void createsTripWithTrimmedTitle() {
        LocalDate startDate = LocalDate.of(2026, 12, 19);
        LocalDate endDate = LocalDate.of(2026, 12, 21);

        Trip trip = Trip.create(7L, " 부산 여행 ", startDate, endDate);

        assertThat(trip.getMemberId()).isEqualTo(7L);
        assertThat(trip.getTitle()).isEqualTo("부산 여행");
        assertThat(trip.getStartDate()).isEqualTo(startDate);
        assertThat(trip.getEndDate()).isEqualTo(endDate);
    }

    @Test
    void rejectsBlankTitle() {
        assertThatThrownBy(() -> Trip.create(7L, "  ", null, null)).isInstanceOfSatisfying(DomainException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(TripDomainErrorCode.TRIP_TITLE_INVALID));
    }

    @Test
    void createsTripWithoutDates(){
        Trip trip = Trip.create(7L,"부산 여행", null, null);
        assertThat(trip.getStartDate()).isNull();
        assertThat(trip.getEndDate()).isNull();

    }
    @Test
    void rejectsTripWithOnlyStartDate() {
        LocalDate startDate = LocalDate.of(2026, 12, 19);

        assertThatThrownBy(() -> Trip.create(7L, "부산 여행", startDate, null))
                .isInstanceOfSatisfying(DomainException.class, exception ->
                        assertThat(exception.getErrorCode())
                                .isEqualTo(TripDomainErrorCode.TRIP_DATES_INVALID)
                );
    }

    @Test
    void rejectsTripWhenStartDateIsAfterEndDate() {
        LocalDate startDate = LocalDate.of(2026, 12, 21);
        LocalDate endDate = LocalDate.of(2026, 12, 19);

        assertThatThrownBy(() -> Trip.create(7L, "부산 여행", startDate, endDate))
                .isInstanceOfSatisfying(DomainException.class, exception ->
                        assertThat(exception.getErrorCode())
                                .isEqualTo(TripDomainErrorCode.TRIP_DATES_INVALID)
                );
    }
}
