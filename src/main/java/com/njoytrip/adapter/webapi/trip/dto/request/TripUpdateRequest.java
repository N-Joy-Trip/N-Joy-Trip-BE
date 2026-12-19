package com.njoytrip.adapter.webapi.trip.dto.request;

import lombok.Getter;

import java.time.LocalDate;

@Getter
public class TripUpdateRequest {
    private String title;
    private LocalDate startDate;
    private LocalDate endDate;
    private boolean startDateProvided;
    private boolean endDateProvided;

    public void setTitle(String title){
        this.title = title;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
        this.startDateProvided = true;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
        this.endDateProvided = true;
    }
}
