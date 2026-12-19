package com.njoytrip.application.trip;

import java.time.LocalDate;

public record TripUpdateCommand(
        String title,
        LocalDate startDate,
        boolean startDateProvided,
        LocalDate endDate,
        boolean endDateProvided
) {
}