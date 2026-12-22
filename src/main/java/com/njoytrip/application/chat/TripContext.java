package com.njoytrip.application.chat;

import java.time.LocalDate;
import java.util.List;

public record TripContext(long planId, String title, LocalDate startDate, LocalDate endDate, List<Visit> visits) {

	public TripContext {
		visits = List.copyOf(visits);
	}

	public record Visit(long placeId, long attractionId, String name, LocalDate visitDate, int visitOrder) {}
}
