package com.njoytrip.domain.chat;

import java.util.List;

import com.njoytrip.domain.attraction.enums.AttractionType;

public record ChatReplyReference(Integer day, Scope scope, List<Place> places, Search search) {

	public ChatReplyReference(Integer day, Scope scope, List<Place> places) {
		this(day, scope, places, null);
	}

	public ChatReplyReference {
		places = List.copyOf(places);
	}

	public enum Scope {
		ITINERARY, VISIT, PLACES, FILTER_SOURCE, SEARCH
	}

	public record Search(String region, String nearbyPlace, AttractionType type) {}

	public record Place(Long visitId, long attractionId, Integer day, Integer visitOrder, String name) {}
}
