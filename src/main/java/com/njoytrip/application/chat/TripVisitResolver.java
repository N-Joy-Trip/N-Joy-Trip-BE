package com.njoytrip.application.chat;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.njoytrip.application.attraction.AttractionNames;
import com.njoytrip.application.chat.TripContext.Visit;

final class TripVisitResolver {

	private TripVisitResolver() {
	}

	static List<Visit> find(ChatContext context, LocalDate date, String placeReference,
		String contextPlaceReference, Integer visitOrder) {
		var visits = context.trip().visits().stream()
			.filter(visit -> date == null || date.equals(visit.visitDate()))
			.toList();
		if (date != null && visitOrder != null) {
			visits = visits.stream().filter(visit -> visit.visitOrder() == visitOrder).toList();
			if (placeReference == null && contextPlaceReference == null) {
				return visits;
			}
		}
		if (placeReference != null && !placeReference.isBlank()) {
			return match(visits, placeReference);
		}
		if (contextPlaceReference != null && !contextPlaceReference.isBlank()) {
			var name = normalizedName(contextPlaceReference);
			boolean mentioned = context.history().stream().anyMatch(turn -> mentions(turn.question(), name) || mentions(turn.answer(), name))
				|| mentions(context.summary(), name);
			return mentioned ? match(visits, contextPlaceReference) : List.of();
		}
		if (context.history().isEmpty()) {
			return visits.stream().filter(visit -> mentions(context.summary(), normalizedName(visit.name()))).toList();
		}
		var last = context.history().getLast();
		return visits.stream().filter(visit -> {
			var name = normalizedName(visit.name());
			return mentions(last.question(), name) || mentions(last.answer(), name);
		}).toList();
	}

	static String visitLabel(TripContext trip, Visit visit) {
		String day = visit.visitDate() == null || trip.startDate() == null ? "날짜 미지정"
			: "Day" + (ChronoUnit.DAYS.between(trip.startDate(), visit.visitDate()) + 1);
		return day + " " + visit.visitOrder() + "번째 " + visit.name();
	}

	static String normalizedName(String name) {
		return AttractionNames.normalizedName(name);
	}

	private static List<Visit> match(List<Visit> visits, String reference) {
		return AttractionNames.match(visits, Visit::name, reference);
	}

	private static boolean mentions(String text, String name) {
		return text != null && !name.isEmpty() && normalizedName(text).contains(name);
	}

}
