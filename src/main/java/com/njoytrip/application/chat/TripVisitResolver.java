package com.njoytrip.application.chat;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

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
		return Normalizer.normalize(name, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
	}

	private static List<Visit> match(List<Visit> visits, String reference) {
		String name = normalizedName(reference);
		var exact = visits.stream().filter(visit -> normalizedName(visit.name()).equals(name)).toList();
		if (!exact.isEmpty() || name.length() < 2) {
			return exact;
		}
		var partial = visits.stream().filter(visit -> normalizedName(visit.name()).contains(name)).toList();
		if (!partial.isEmpty() || name.length() < 4) {
			return partial;
		}
		return visits.stream().filter(visit -> oneEditApart(name, normalizedName(visit.name()))
			|| Arrays.stream(visit.name().split("\\s+"))
				.map(TripVisitResolver::normalizedName).anyMatch(word -> oneEditApart(name, word))).toList();
	}

	private static boolean mentions(String text, String name) {
		return text != null && !name.isEmpty() && normalizedName(text).contains(name);
	}

	private static boolean oneEditApart(String first, String second) {
		if (first.length() > second.length()) {
			return oneEditApart(second, first);
		}
		int difference = second.length() - first.length();
		if (difference > 1) {
			return false;
		}
		int prefix = 0;
		while (prefix < first.length() && first.charAt(prefix) == second.charAt(prefix)) {
			prefix++;
		}
		int skip = difference == 0 ? 1 : 0;
		return prefix == first.length() || first.regionMatches(prefix + skip, second, prefix + 1, first.length() - prefix - skip);
	}
}
