package com.njoytrip.domain.attraction.enums;

public enum AttractionType {
	TOURIST_SPOT, CULTURAL_FACILITY, FESTIVAL, LEISURE_SPORTS,
	ACCOMMODATION, SHOPPING, RESTAURANT;

	public boolean isSupported() {
		return this != FESTIVAL;
	}
}
