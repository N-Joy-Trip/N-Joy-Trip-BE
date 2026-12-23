package com.njoytrip.application.chat;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.njoytrip.application.chat.InterpretedQuestion.LookupScope;
import com.njoytrip.application.chat.TripContext.Visit;
import com.njoytrip.domain.chat.ChatReplyReference;
import com.njoytrip.domain.chat.ChatReplyReference.Scope;

final class ChatActivityLookup {

	private static final Pattern WORD_BREAK = Pattern.compile("[^\\p{L}\\p{N}]+");
	private static final int MIN_SHARED_WORD_LENGTH = 4;

	private ChatActivityLookup() {}

	static Optional<ChatItineraryAnswer> answer(ChatContext context, InterpretedQuestion question) {
		boolean requested = question.intent() == ChatIntent.ITINERARY_INFO && question.lookupScope() == LookupScope.ACTIVITY;
		var previousScope = ChatFollowUp.reference(context).scope();
		boolean recoverable = question.intent() == ChatIntent.ITINERARY_INFO && question.searchQuery() == null
			|| question.intent() == ChatIntent.OTHER && (previousScope == Scope.ITINERARY || previousScope == Scope.VISIT);
		if (!requested && !recoverable) {
			return Optional.empty();
		}
		var trip = context.trip();
		Integer day = ChatFollowUp.explicitLookupDay(context);
		if (day != null && (trip.startDate() == null || trip.endDate() == null
			|| day > ChronoUnit.DAYS.between(trip.startDate(), trip.endDate()) + 1)) {
			return Optional.of(new ChatItineraryAnswer("여행 기간에 포함된 일차를 알려 주세요.", null, null));
		}
		LocalDate date = day == null ? null : trip.startDate().plusDays(day - 1L);
		var visits = trip.visits().stream().filter(visit -> visit.memo() != null && !visit.memo().isBlank())
			.filter(visit -> date == null || date.equals(visit.visitDate())).toList();
		var term = question.searchQuery();
		List<Visit> matches = exactMatches(visits, term);
		if (matches.isEmpty()) {
			matches = keywordMatches(visits, term == null || term.isBlank() ? context.question() : term);
		}
		if (matches.isEmpty()) {
			return requested ? Optional.of(new ChatItineraryAnswer("일정 메모에서 해당 활동을 찾지 못했어요.", null, null))
				: Optional.empty();
		}
		var shown = matches.stream().limit(5).toList();
		var safe = shown.stream().map(visit -> label(trip, visit)).collect(Collectors.joining("\n"));
		var text = shown.stream().map(visit -> label(trip, visit) + "\n메모: " + visit.memo()).collect(Collectors.joining("\n\n"));
		if (shown.size() > 1) {
			text = "해당 활동이 적힌 방문이 여러 곳이에요.\n" + text;
		}
		var reference = new ChatReplyReference(day != null ? day : shown.size() == 1 ? ChatFollowUp.dayOf(trip, shown.getFirst().visitDate()) : null,
			shown.size() == 1 ? Scope.VISIT : Scope.ITINERARY,
			shown.stream().map(visit -> ChatFollowUp.visitReference(trip, visit)).toList());
		return Optional.of(new ChatItineraryAnswer(text, safe, reference));
	}

	private static String label(TripContext trip, Visit visit) {
		String label = TripVisitResolver.visitLabel(trip, visit);
		return visit.visitDate() == null ? label : label + " (" + visit.visitDate() + ")";
	}

	private static List<Visit> exactMatches(List<Visit> visits, String term) {
		if (term == null || term.isBlank()) {
			return List.of();
		}
		String key = TripVisitResolver.normalizedName(term);
		return visits.stream().filter(visit -> TripVisitResolver.normalizedName(visit.memo()).contains(key)).toList();
	}

	private static List<Visit> keywordMatches(List<Visit> visits, String phrase) {
		var words = words(phrase);
		var scored = visits.stream().map(visit -> {
			var memoWords = words(visit.memo());
			long score = words.stream().mapToLong(word -> memoWords.stream()
				.mapToInt(other -> sharedPrefix(word, other)).max().orElse(0)).sum();
			return new Match(visit, score);
		}).toList();
		long best = scored.stream().mapToLong(Match::score).max().orElse(0);
		return best == 0 ? List.of() : scored.stream().filter(match -> match.score() == best).map(Match::visit).toList();
	}

	private static List<String> words(String phrase) {
		return Arrays.stream(WORD_BREAK.split(phrase)).map(TripVisitResolver::normalizedName)
			.filter(word -> word.length() >= MIN_SHARED_WORD_LENGTH).distinct().toList();
	}

	private static int sharedPrefix(String first, String second) {
		int length = 0;
		while (length < Math.min(first.length(), second.length()) && first.charAt(length) == second.charAt(length)) {
			length++;
		}
		return length >= MIN_SHARED_WORD_LENGTH ? length : 0;
	}

	private record Match(Visit visit, long score) {}
}
