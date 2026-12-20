package com.njoytrip.domain.trip;

import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.common.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class TripPlaceTest {
    private final TripPlace place = TripPlace.create(
            Trip.create(7L, "서울 여행", null, null), mock(Attraction.class), 1);

    @Test
    void emptyMemoCanBeUpdatedAndDeleted() {
        place.createMemo("");
        String content = "가".repeat(2000);
        place.updateMemo(content);
        assertThat(place.getMemo()).isEqualTo(content);

        place.updateMemo("");
        assertThat(place.hasMemo()).isTrue();
        assertThat(place.getMemo()).isEmpty();

        place.deleteMemo();
        assertThat(place.hasMemo()).isFalse();
        assertThat(place.getMemo()).isNull();
    }

    @Test
    void invalidUpdatesPreserveExistingMemo() {
        place.createMemo("기존 메모");
        for (String invalid : new String[]{null, "가".repeat(2001)}) {
            DomainException error = assertThrows(DomainException.class, () -> place.updateMemo(invalid));
            assertThat(error.getErrorCode()).isEqualTo(TripDomainErrorCode.TRIP_MEMO_INVALID);
            assertThat(place.getMemo()).isEqualTo("기존 메모");
        }
    }

    @Test
    void missingMemoCannotBeUpdatedOrDeleted() {
        DomainException update = assertThrows(DomainException.class, () -> place.updateMemo("수정"));
        DomainException delete = assertThrows(DomainException.class, place::deleteMemo);
        assertThat(update.getErrorCode()).isEqualTo(TripDomainErrorCode.TRIP_MEMO_NOT_FOUND);
        assertThat(delete.getErrorCode()).isEqualTo(TripDomainErrorCode.TRIP_MEMO_NOT_FOUND);
        assertThat(place.hasMemo()).isFalse();
    }
}
