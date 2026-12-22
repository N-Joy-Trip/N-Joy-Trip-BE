package com.njoytrip.application.trip.required;

import com.njoytrip.domain.trip.TripPlace;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TripPlaceRepository extends Repository<TripPlace, Long> {
    TripPlace save(TripPlace tripPlace);

    void delete(TripPlace tripPlace);

    List<TripPlace> findAllByTrip_Id(Long planId);

    @Query("""
            select place from TripPlace place join fetch place.attraction
            where place.trip.id = :planId
            order by place.visitDate asc nulls last, place.visitOrder, place.id
            """)
    List<TripPlace> findItinerary(@Param("planId") Long planId);

    Optional<TripPlace> findByIdAndTripId(Long id, Long tripId);

    List<TripPlace> findAllByTripIdAndVisitDateOrderByVisitOrderAsc(Long tripId, LocalDate visitDate);

    List<TripPlace> findAllByTripIdAndVisitDateIsNotNullOrderByVisitDateAscVisitOrderAsc(Long tripId);

    @Query("""
                SELECT COALESCE(MAX(tp.visitOrder), 0)
                        FROM TripPlace tp
                        WHERE tp.trip.id = :tripId
                          AND tp.visitDate IS NULL
            """)
    int findMaxVisitOrderByTripIdAndVisitDateIsNull(@Param("tripId") Long tripId);
}
