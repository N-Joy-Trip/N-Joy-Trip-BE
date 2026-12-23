package com.njoytrip.domain.chat;

import java.util.List;

public record ChatReplyReference(Integer day, Scope scope, List<Place> places) {

	public ChatReplyReference {
		places = List.copyOf(places);
	}

	public enum Scope {
		ITINERARY, VISIT, PLACES, FILTER_SOURCE
	}

	public record Place(Long visitId, long attractionId, Integer day, Integer visitOrder, String name) {}
}
