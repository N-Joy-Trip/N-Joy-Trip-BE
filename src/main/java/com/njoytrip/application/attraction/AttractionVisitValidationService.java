package com.njoytrip.application.attraction;

import java.time.LocalDate;
import java.time.LocalTime;

import org.springframework.stereotype.Service;

import com.njoytrip.application.attraction.provider.AttractionFinder;
import com.njoytrip.application.attraction.provider.AttractionVisitValidator;
import com.njoytrip.domain.attraction.VisitAvailability;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class AttractionVisitValidationService implements AttractionVisitValidator {

	private final AttractionFinder attractionFinder;
	private final OperatingInfoAssessment assessment;

	@Override
	public VisitAvailability validateDay(long attractionId, LocalDate visitDate) {
		var attraction = attractionFinder.findById(attractionId);
		return assessment.assess(attraction.getOperatingInfo(), visitDate, null, null);
	}

	@Override
	public VisitAvailability validate(long attractionId, LocalDate visitDate, LocalTime start, LocalTime end) {
		var attraction = attractionFinder.findById(attractionId);
		return assessment.assess(attraction.getOperatingInfo(), visitDate, start, end);
	}
}
