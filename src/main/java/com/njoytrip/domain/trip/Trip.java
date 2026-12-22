package com.njoytrip.domain.trip;

import com.njoytrip.domain.BaseEntity;
import com.njoytrip.domain.common.DomainException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Table(name = "trip")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trip extends BaseEntity {

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(nullable = false)
    private long revision;

    public void increaseRevision() {
        revision++;
    }

    public static Trip create(Long memberId, String title, LocalDate startDate, LocalDate endDate) {


        validateDetails(title, startDate, endDate);
        Trip trip = new Trip();
        trip.memberId = memberId;
        trip.title = title.strip();
        trip.startDate = startDate;
        trip.endDate = endDate;
        return trip;
    }

    public void update( String title, LocalDate startDate, LocalDate endDate) {
        validateDetails(title, startDate, endDate);
        this.title = title.strip();
        this.startDate = startDate;
        this.endDate = endDate;

    }

    public boolean containsDate(LocalDate date){
        if(date == null || startDate == null || endDate == null){
            return false;
        }
        return !date.isBefore(startDate) && !date.isAfter(endDate);
    }

    private static void validateDetails(String title, LocalDate startDate, LocalDate endDate) {
        if (title == null || title.isBlank() || title.strip().length() > 100) {
            throw new DomainException(TripDomainErrorCode.TRIP_TITLE_INVALID);
        }
        boolean onlyOneDateGiven = (startDate == null) != (endDate == null);
        boolean datesAreReversed = startDate != null && endDate != null && startDate.isAfter(endDate);

        if (onlyOneDateGiven || datesAreReversed) {
            throw new DomainException(TripDomainErrorCode.TRIP_DATES_INVALID);
        }
    }
}