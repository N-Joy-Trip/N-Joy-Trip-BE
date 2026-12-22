package com.njoytrip.application.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.njoytrip.application.trip.required.TripPlaceRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.common.DomainException;
import com.njoytrip.domain.trip.TripPlace;

@SpringBootTest
class TripRevisionTest {

    private static final long OWNER = 7L;
    private static final LocalDate FIRST_DAY = LocalDate.of(2027, 1, 2);
    private static final LocalDate SECOND_DAY = FIRST_DAY.plusDays(1);

    @Autowired TripModifyService trips;
    @Autowired TripPlaceModifyService places;
    @Autowired TripQueryService queries;
    @Autowired TripRepository tripRepository;
    @Autowired TripPlaceRepository placeRepository;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired EntityManager em;

    @Test
    @Transactional
    void incrementsOnceForDateChangeIncludingUnassignedVisits() {
        var ids = createTrip();
        assertThat(revision(ids)).isZero();
        long first = addPlace(ids);
        long second = addPlace(ids);
        places.movePlace(ids.tripId(), OWNER, first, FIRST_DAY, null);
        places.movePlace(ids.tripId(), OWNER, second, FIRST_DAY, null);
        assertThat(revision(ids)).isEqualTo(4);

        trips.update(ids.tripId(), OWNER, new TripUpdateCommand("속초", SECOND_DAY, true, SECOND_DAY, true));

        assertThat(revision(ids)).isEqualTo(5);
        assertThat(placeRepository.findAllByTripIdAndVisitDateOrderByVisitOrderAsc(ids.tripId(), null))
                .extracting(TripPlace::getId).containsExactly(first, second);
    }

    @Test
    @Transactional
    void incrementsForReorderAndDeleteButKeepsRevisionForTitleMemoAndNoOpMove() {
        var ids = createTrip();
        long first = addPlace(ids);
        long second = addPlace(ids);
        places.movePlace(ids.tripId(), OWNER, first, null, second);
        places.movePlace(ids.tripId(), OWNER, second, null, null);
        trips.update(ids.tripId(), OWNER, new TripUpdateCommand("새 제목", FIRST_DAY, true, SECOND_DAY, true));
        places.createMemo(ids.tripId(), OWNER, first, "메모");
        places.updateMemo(ids.tripId(), OWNER, first, "새 메모");
        places.deleteMemo(ids.tripId(), OWNER, first);
        assertThat(revision(ids)).isEqualTo(2);

        places.movePlace(ids.tripId(), OWNER, second, null, first);
        assertThat(revision(ids)).isEqualTo(3);
        assertThat(placeRepository.findAllByTripIdAndVisitDateOrderByVisitOrderAsc(ids.tripId(), null))
                .extracting(TripPlace::getId).containsExactly(second, first);
        places.deletePlace(ids.tripId(), OWNER, second);
        assertThat(revision(ids)).isEqualTo(4);
    }

    @Test
    void keepsRevisionAndVisitsWhenChangesFailOrRollBack() {
        var tx = new TransactionTemplate(transactionManager);
        var ids = tx.execute(status -> createTrip());
        try {
            long placeId = addPlace(ids);
            assertThatThrownBy(() -> places.movePlace(ids.tripId(), OWNER, placeId, FIRST_DAY.minusDays(1), null))
                    .isInstanceOf(DomainException.class);
            tx.executeWithoutResult(status -> {
                addPlace(ids);
                status.setRollbackOnly();
            });

            assertThat(revision(ids)).isEqualTo(1);
            assertThat(placeRepository.findAllByTripIdAndVisitDateOrderByVisitOrderAsc(ids.tripId(), null))
                    .extracting(TripPlace::getId).containsExactly(placeId);
        } finally {
            cleanup(tx, ids);
        }
    }

    @Test
    void concurrentAddsBothIncrementTheSameTripRevision() throws Exception {
        var tx = new TransactionTemplate(transactionManager);
        var ids = tx.execute(status -> createTrip());
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Long> add = () -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent add did not start");
                }
                return addPlace(ids);
            };
            var first = executor.submit(add);
            var second = executor.submit(add);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS)).isNotEqualTo(second.get(10, TimeUnit.SECONDS));
            assertThat(revision(ids)).isEqualTo(2);
            assertThat(placeRepository.findAllByTripIdAndVisitDateOrderByVisitOrderAsc(ids.tripId(), null))
                    .extracting(TripPlace::getVisitOrder).containsExactly(1, 2);
        } finally {
            cleanup(tx, ids);
        }
    }

    private TripIds createTrip() {
        var trip = trips.create(OWNER, "속초", FIRST_DAY, SECOND_DAY);
        var attraction = Attraction.create(null, "박물관", null, null, AttractionType.TOURIST_SPOT,
                new Coordinate(38.2, 128.5), "속초", new OperatingInfo(null, null, null, null));
        em.persist(attraction);
        return new TripIds(trip.getId(), attraction.getId());
    }

    private long revision(TripIds ids) {
        return queries.findPlan(ids.tripId(), OWNER).getRevision();
    }

    private long addPlace(TripIds ids) {
        return places.addPlace(ids.tripId(), OWNER, ids.attractionId()).getId();
    }

    private void cleanup(TransactionTemplate tx, TripIds ids) {
        tx.executeWithoutResult(status -> {
            for (var place : placeRepository.findAllByTripIdAndVisitDateOrderByVisitOrderAsc(ids.tripId(), null)) {
                em.remove(place);
            }
            tripRepository.findByIdAndMemberId(ids.tripId(), OWNER).ifPresent(em::remove);
            em.remove(em.getReference(Attraction.class, ids.attractionId()));
        });
    }

    private record TripIds(long tripId, long attractionId) {}
}
