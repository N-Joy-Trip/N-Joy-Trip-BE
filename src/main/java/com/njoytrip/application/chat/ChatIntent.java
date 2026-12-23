package com.njoytrip.application.chat;

public enum ChatIntent {
	PLACE_INFO, VISIT_MEMO, ITINERARY_INFO, NEXT_VISIT, CHANGE_HISTORY, FILTER_PLACES, RECOMMENDATION, CREATE_ITINERARY, MODIFY_ITINERARY, OTHER, OFF_TOPIC;

	public boolean isItineraryLookup() {
		return this == VISIT_MEMO || this == ITINERARY_INFO || this == NEXT_VISIT;
	}
}
