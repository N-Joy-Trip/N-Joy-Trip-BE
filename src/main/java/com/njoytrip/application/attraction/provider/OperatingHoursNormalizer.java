package com.njoytrip.application.attraction.provider;

import java.time.LocalTime;
import java.util.List;

public interface OperatingHoursNormalizer {

	Hours normalize(String operatingHours);

	record Hours(LocalTime opensAt, LocalTime closesAt, List<String> notes) {
		public Hours {
			notes = List.copyOf(notes);
		}
	}
}
