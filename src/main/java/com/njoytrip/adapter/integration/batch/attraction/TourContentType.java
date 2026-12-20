package com.njoytrip.adapter.integration.batch.attraction;

import com.njoytrip.domain.attraction.enums.AttractionType;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
enum TourContentType {

	TOURIST_SPOT(12, AttractionType.TOURIST_SPOT, "usetime", "restdate", "parking", "infocenter"),
	CULTURAL_FACILITY(14, AttractionType.CULTURAL_FACILITY, "usetimeculture", "restdateculture", "parkingculture",
		"infocenterculture"),
	FESTIVAL(15, AttractionType.FESTIVAL, "playtime", "", "", "sponsor1tel"),
	LEISURE_SPORTS(28, AttractionType.LEISURE_SPORTS, "usetimeleports", "restdateleports", "parkingleports",
		"infocenterleports"),
	ACCOMMODATION(32, AttractionType.ACCOMMODATION, "", "", "parkinglodging", "infocenterlodging"),
	SHOPPING(38, AttractionType.SHOPPING, "opentime", "restdateshopping", "parkingshopping", "infocentershopping"),
	RESTAURANT(39, AttractionType.RESTAURANT, "opentimefood", "restdatefood", "parkingfood", "infocenterfood");

	private final int id;
	private final AttractionType attractionType;
	private final String hoursField;
	private final String closedDaysField;
	private final String parkingField;
	private final String phoneField;

	static TourContentType from(AttractionType attractionType) {
		return valueOf(attractionType.name());
	}
}
