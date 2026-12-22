package com.njoytrip.application.attraction.provider;

import java.time.LocalDate;
import java.time.LocalTime;

import com.njoytrip.domain.attraction.VisitAvailability;

public interface AttractionVisitValidator {

	VisitAvailability validateDay(long attractionId, LocalDate visitDate);

	VisitAvailability validate(long attractionId, LocalDate visitDate, LocalTime start, LocalTime end);
}
