package com.njoytrip.application.attraction;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.njoytrip.application.attraction.provider.OperatingHoursNormalizer;
import com.njoytrip.application.attraction.provider.OperatingHoursNormalizer.Hours;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.VisitAvailability;

@Service
public class OperatingInfoAssessment {

	private static final Pattern LABELED_RANGE = Pattern.compile(
		"\\s*(?:영업시간\\s*[:：]?\\s*)?오픈\\s*[:：]?\\s*(\\d{2}:\\d{2})\\s*[/,]\\s*마감\\s*[:：]?\\s*(\\d{2}:\\d{2})\\s*");

	private final Optional<OperatingHoursNormalizer> normalizer;
	private final Map<String, Hours> cache = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Hours> eldest) {
			return size() > 512;
		}
	});

	public OperatingInfoAssessment(Optional<OperatingHoursNormalizer> normalizer) {
		this.normalizer = normalizer;
	}

	public VisitAvailability assess(OperatingInfo info, LocalDate date, LocalTime start, LocalTime end) {
		var result = original(info, date, start, end);
		if (canNormalize(info, result)) {
			String raw = info.operatingHours();
			var hours = cache.get(raw);
			if (hours == null) {
				hours = normalize(raw);
			}
			return verifyNormalized(info, date, start, end, hours);
		}
		return result;
	}

	/** Approval uses the latest DB values and never calls the model while holding database locks. */
	public VisitAvailability verifyCached(OperatingInfo info, LocalDate date, LocalTime start, LocalTime end) {
		var result = original(info, date, start, end);
		if (canNormalize(info, result)) {
			return verifyNormalized(info, date, start, end, cache.get(info.operatingHours()));
		}
		return result;
	}

	private static VisitAvailability original(OperatingInfo info, LocalDate date, LocalTime start, LocalTime end) {
		return start == null && end == null ? OperatingInfo.verifyVisitDay(info, date)
			: OperatingInfo.verifyVisit(info, date, start, end);
	}

	private boolean canNormalize(OperatingInfo info, VisitAvailability result) {
		return result == VisitAvailability.NEEDS_CONFIRMATION && normalizer.isPresent()
			&& info != null && info.operatingHours() != null && !info.operatingHours().isBlank()
			&& info.operatingHours().length() <= 4000;
	}

	private Hours normalize(String raw) {
		try {
			var hours = normalizer.orElseThrow().normalize(raw);
			if (hours != null) {
				cache.put(raw, hours);
			}
			return hours;
		} catch (RuntimeException unavailable) {
			// Retain the unknown result when normalization is unavailable.
			return null;
		}
	}

	private static VisitAvailability verifyNormalized(OperatingInfo info, LocalDate date, LocalTime start, LocalTime end,
		Hours hours) {
		if (hours == null) {
			return VisitAvailability.NEEDS_CONFIRMATION;
		}
		var source = LABELED_RANGE.matcher(info.operatingHours());
		// Verify both times against the entire source. A model that omits a note cannot turn a conditional rule into hours.
		if (!hours.notes().isEmpty() || hours.opensAt() == null || hours.closesAt() == null || !source.matches()
			|| !source.group(1).equals(hours.opensAt().toString()) || !source.group(2).equals(hours.closesAt().toString())) {
			return VisitAvailability.NEEDS_CONFIRMATION;
		}
		var normalized = new OperatingInfo(info.phoneNumber(), hours.opensAt() + "~" + hours.closesAt(),
			info.closedDays(), info.parkingAvailable(), info.operatingPeriod(), info.reservationGuide(), info.usageFee(),
			info.facilities(), info.eventStartDate(), info.eventEndDate(), info.eventPlace());
		return original(normalized, date, start, end);
	}
}
