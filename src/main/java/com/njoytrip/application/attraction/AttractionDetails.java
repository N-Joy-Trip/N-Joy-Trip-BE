package com.njoytrip.application.attraction;

import java.util.List;

import com.njoytrip.domain.attraction.OperatingInfo;

public record AttractionDetails(String description, OperatingInfo operatingInfo, List<Fact> facts) {

	public AttractionDetails(String description, OperatingInfo operatingInfo) {
		this(description, operatingInfo, List.of());
	}

	public record Fact(String label, String value) {
	}
}
