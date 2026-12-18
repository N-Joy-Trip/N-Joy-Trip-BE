package com.njoytrip.domain.trip;

import com.njoytrip.domain.BaseEntity;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.common.DomainException;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDate;

import static java.util.Objects.requireNonNull;

@Entity
@Table(name = "trip_place")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TripPlace extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Trip trip;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attraction_id", nullable = false)
    private Attraction attraction;

    @Column(name = "visit_order", nullable = false)
    private int visitOrder;

    @Column(name = "visit_date")
    private LocalDate visitDate;

    public static TripPlace create(Trip trip, Attraction attraction, int visitOrder) {
        validateVisitOrder(visitOrder);
        TripPlace tripPlace = new TripPlace();
        tripPlace.trip = requireNonNull(trip);
        tripPlace.attraction = requireNonNull(attraction);
        tripPlace.visitOrder = visitOrder;
        return tripPlace;
    }

    public void move(LocalDate visitDate, int visitOrder) {
        validateVisitOrder(visitOrder);

        if (visitDate != null && !trip.containsDate(visitDate)) {
            throw new DomainException(TripDomainErrorCode.TRIP_PLACE_DATE_INVALID);
        }
        this.visitDate = visitDate;
        this.visitOrder = visitOrder;
    }


    private static void validateVisitOrder(int visitOrder) {
        if (visitOrder < 1) {
            throw new DomainException(TripDomainErrorCode.TRIP_PLACE_ORDER_INVALID);
        }
    }
}
