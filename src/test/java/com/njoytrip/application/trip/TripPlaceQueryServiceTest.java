package com.njoytrip.application.trip;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.common.DomainException;
import com.njoytrip.domain.trip.Trip;
import com.njoytrip.domain.trip.TripDomainErrorCode;
import com.njoytrip.domain.trip.TripPlace;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
class TripPlaceQueryServiceTest {
    @Autowired TripPlaceQueryService service;
    @Autowired EntityManager em;

    private final Trip trip = Trip.create(7L, "서울", null, null);
    private TripPlace place;

    @BeforeEach
    void setUp() {
        Attraction attraction = Attraction.create(null, "경복궁", null, null, AttractionType.TOURIST_SPOT,
                new Coordinate(37.5, 127.0), "서울", new OperatingInfo(null, null, null, null));
        em.persist(trip);
        em.persist(attraction);
        place = TripPlace.create(trip, attraction, 1);
        em.persist(place);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "입장 시간 확인"})
    void returnsStoredMemoIncludingEmptyString(String memo) {
        place.createMemo(memo);
        em.flush();
        em.clear();
        assertThat(service.findMemo(trip.getId(), 7L, place.getId())).isEqualTo(memo);
    }

    @Test
    void rejectsMissingMemo() {
        DomainException error = assertThrows(DomainException.class,
                () -> service.findMemo(trip.getId(), 7L, place.getId()));
        assertThat(error.getErrorCode()).isEqualTo(TripDomainErrorCode.TRIP_MEMO_NOT_FOUND);
    }

    @Test
    void rejectsOtherMember() {
        place.createMemo("개인 메모");
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.findMemo(trip.getId(), 9L, place.getId()));
        assertThat(error.getErrorCode()).isEqualTo(TripErrorCode.TRIP_NOT_FOUND);
    }

    @Test
    void rejectsPlaceFromAnotherPlanOfSameMember() {
        Trip other = Trip.create(7L, "부산", null, null);
        em.persist(other);
        place.createMemo("서울 메모");
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.findMemo(other.getId(), 7L, place.getId()));
        assertThat(error.getErrorCode()).isEqualTo(TripErrorCode.TRIP_PLACE_NOT_FOUND);
    }
}
