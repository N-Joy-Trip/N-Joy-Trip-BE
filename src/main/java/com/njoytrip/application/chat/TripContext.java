package com.njoytrip.application.chat;

import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;

public record TripContext(long planId, String title, LocalDate startDate, LocalDate endDate, List<Visit> visits, long revision) {

	public TripContext {
		visits = List.copyOf(visits);
	}

	public TripContext(long planId, String title, LocalDate startDate, LocalDate endDate, List<Visit> visits) {
		this(planId, title, startDate, endDate, visits, 0);
	}

	public record Visit(long placeId, long attractionId, String name, LocalDate visitDate, int visitOrder, @JsonIgnore String memo) {
		public Visit(long placeId, long attractionId, String name, LocalDate visitDate, int visitOrder) {
			this(placeId, attractionId, name, visitDate, visitOrder, null);
		}
	}
}
