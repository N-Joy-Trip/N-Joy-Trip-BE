package com.njoytrip.application.attraction.required;

import java.util.List;
import java.util.Optional;

import com.njoytrip.application.attraction.AttractionDetails.Fact;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;

public interface AttractionDetailsSource {

	Optional<String> findOverview(String contentId);

	Optional<OperatingDetails> findOperatingInfo(String contentId, AttractionType attractionType);

	record OperatingDetails(OperatingInfo info, List<Fact> facts) {
	}
}
