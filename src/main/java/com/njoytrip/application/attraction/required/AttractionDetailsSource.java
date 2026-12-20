package com.njoytrip.application.attraction.required;

import java.util.Optional;

import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;

public interface AttractionDetailsSource {

	Optional<String> findOverview(String contentId);

	Optional<OperatingInfo> findOperatingInfo(String contentId, AttractionType attractionType);
}
