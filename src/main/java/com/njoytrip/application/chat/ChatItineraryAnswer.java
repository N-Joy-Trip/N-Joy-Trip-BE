package com.njoytrip.application.chat;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import com.njoytrip.application.chat.TripContext.Visit;
import com.njoytrip.application.chat.InterpretedQuestion.LookupScope;
import com.njoytrip.domain.chat.ChatReplyReference;
import com.njoytrip.domain.chat.ChatReplyReference.Place;
import com.njoytrip.domain.chat.ChatReplyReference.Scope;

record ChatItineraryAnswer(String text, String contextText, ChatReplyReference reference) {

	private static final int MAX_ANSWER_LENGTH = 12_000;
	private static final Comparator<Visit> VISIT_ORDER = Comparator
		.comparing(Visit::visitDate, Comparator.nullsLast(Comparator.naturalOrder()))
		.thenComparingInt(Visit::visitOrder)
		.thenComparingLong(Visit::placeId);

	static ChatItineraryAnswer resolve(ChatContext context, InterpretedQuestion question) {
		var trip = context.trip();
		Integer order = ChatFollowUp.visitOrder(context, question);
		boolean ordinalLookup = ChatFollowUp.isOrdinalLookup(context);
		var intent = ordinalLookup && question.intent() == ChatIntent.NEXT_VISIT
			? ChatIntent.ITINERARY_INFO : question.intent();
		LocalDate date = null;
		var previous = ChatFollowUp.reference(context);
		Integer day = ChatFollowUp.lookupDay(context, question);
		if (day == null && question.lookupScope() == LookupScope.DAY) {
			day = previous.day();
		}
		if (day != null) {
			if (trip.startDate() == null || trip.endDate() == null) {
				return plain("여행 날짜가 아직 정해지지 않았어요. 확인할 장소명을 알려 주세요.");
			}
			date = trip.startDate().plusDays(day - 1L);
			if (date.isAfter(trip.endDate())) {
				return plain("여행 기간에 포함된 일차를 알려 주세요.");
			}
		}
		if (order != null && date == null && (previous.day() == null || previous.scope() == Scope.FILTER_SOURCE)) {
			return plain("몇 일차의 방문 순서를 확인할까요?");
		}
		String reference = ordinalLookup || question.searchQuery() == null || question.searchQuery().isBlank()
			? null : question.searchQuery();
		boolean hasVisitFilter = reference != null || order != null;
		if (question.lookupScope() == LookupScope.DAY && date == null) {
			return plain("몇 일차 일정을 확인할까요?");
		}
		if (order == null && (question.lookupScope() == LookupScope.TRIP || question.lookupScope() == LookupScope.DAY
			|| (!hasVisitFilter && (intent == ChatIntent.ITINERARY_INFO
				|| (intent == ChatIntent.VISIT_MEMO && date != null))))) {
			return schedule(trip, date);
		}
		var matches = ChatFollowUp.visits(context, ChatFollowUp.ordinalDate(context, question, date, order), reference, null, order);
		if (matches.isEmpty() && intent == ChatIntent.ITINERARY_INFO
			&& reference != null && order == null) {
			matches = findInMemos(trip, date, reference);
		}
		if (matches.isEmpty()) {
			var dateForLookup = date;
			boolean emptyDay = date != null && trip.visits().stream().noneMatch(visit -> Objects.equals(visit.visitDate(), dateForLookup));
			ChatFollowUp.logResolution(context, "lookup", matches, null, null, emptyDay ? "empty_day" : "visit_not_found");
			if (emptyDay) {
				return plain(dayLabel(trip, date) + "에 저장된 방문 장소가 없어요.");
			}
			return plain(intent == ChatIntent.NEXT_VISIT
				? "어느 장소 다음 일정을 확인할까요? 방금 방문한 장소나 방문 순서를 알려 주세요."
				: "일정에서 해당 방문을 찾지 못했어요. 메모를 확인할 장소명을 알려 주세요.");
		}
		if (matches.size() > 1) {
			ChatFollowUp.logResolution(context, "lookup", matches, null, null, "ambiguous_visit");
			var choices = matches.stream().limit(5).map(visit -> TripVisitResolver.visitLabel(trip, visit))
				.collect(Collectors.joining(", "));
			return plain("어느 방문을 확인할까요? " + choices);
		}
		var visit = matches.getFirst();
		ChatFollowUp.logResolution(context, "lookup", matches, visit.placeId(), null, "target_resolved");
		return switch (intent) {
			case NEXT_VISIT -> nextVisit(trip, visit);
			case VISIT_MEMO -> memo(visit, trip);
			default -> visitAnswer(trip, visit, "");
		};
	}

	private static ChatItineraryAnswer schedule(TripContext trip, LocalDate date) {
		var visits = trip.visits().stream()
			.filter(visit -> date == null || date.equals(visit.visitDate())).sorted(VISIT_ORDER).toList();
		var heading = trip.title() + "\n" + (date != null ? dayLabel(trip, date) : tripPeriod(trip));
		var text = new StringBuilder(heading);
		var safeContext = new StringBuilder(heading);
		if (visits.isEmpty()) {
			return plain(heading + "\n저장된 방문 장소가 없어요.");
		}

		var shown = new ArrayList<Place>();
		LocalDate previousDate = null;
		for (int i = 0; i < visits.size(); i++) {
			var visit = visits.get(i);
			var label = new StringBuilder();
			if (date == null && (i == 0 || !Objects.equals(previousDate, visit.visitDate()))) {
				label.append("\n\n").append(dayLabel(trip, visit.visitDate()));
			}
			label.append("\n").append(visit.visitOrder()).append(". ").append(visit.name());
			String memo = "\n   메모: " + memoText(visit);
			if (text.length() + label.length() + memo.length() > MAX_ANSWER_LENGTH) {
				String guidance = "\n\n이어서 확인할 일차나 장소를 알려 주세요.";
				text.append(guidance);
				safeContext.append(guidance);
				break;
			}
			text.append(label).append(memo);
			safeContext.append(label);
			shown.add(ChatFollowUp.visitReference(trip, visit));
			previousDate = visit.visitDate();
		}
		return new ChatItineraryAnswer(text.toString(), safeContext.toString(),
			new ChatReplyReference(ChatFollowUp.dayOf(trip, date), Scope.ITINERARY, shown));
	}

	private static List<Visit> findInMemos(TripContext trip, LocalDate date, String reference) {
		String keyword = TripVisitResolver.normalizedName(reference);
		return trip.visits().stream().filter(visit -> date == null || date.equals(visit.visitDate()))
			.filter(visit -> visit.memo() != null && TripVisitResolver.normalizedName(visit.memo()).contains(keyword))
			.sorted(VISIT_ORDER)
			.toList();
	}

	private static ChatItineraryAnswer nextVisit(TripContext trip, Visit source) {
		if (source.visitDate() == null) {
			return plain(source.name() + "은 방문 날짜가 정해지지 않았어요. 다음 방문을 확인할 일차와 장소를 알려 주세요.");
		}
		return trip.visits().stream()
			.filter(visit -> visit.visitDate() != null && VISIT_ORDER.compare(visit, source) > 0)
			.min(VISIT_ORDER)
			.map(visit -> visitAnswer(trip, visit, "다음 방문은 "))
			.orElseGet(() -> plain(source.name() + " 이후에 저장된 방문은 없어요."));
	}

	private static ChatItineraryAnswer visitAnswer(TripContext trip, Visit visit, String prefix) {
		String heading = prefix + TripVisitResolver.visitLabel(trip, visit) + "입니다.";
		return forVisit(trip, visit, heading + "\n메모: " + memoText(visit), heading);
	}

	private static ChatItineraryAnswer memo(Visit visit, TripContext trip) {
		if (visit.memo() == null) {
			return forVisit(trip, visit, visit.name() + "에 저장된 메모가 없어요.", TripVisitResolver.visitLabel(trip, visit));
		}
		if (visit.memo().isEmpty()) {
			return forVisit(trip, visit, visit.name() + "에 저장된 메모가 비어 있어요.", TripVisitResolver.visitLabel(trip, visit));
		}
		return forVisit(trip, visit, visit.memo(), TripVisitResolver.visitLabel(trip, visit) + "의 메모를 확인했어요.");
	}

	private static ChatItineraryAnswer forVisit(TripContext trip, Visit visit, String text, String safeContext) {
		var place = ChatFollowUp.visitReference(trip, visit);
		return new ChatItineraryAnswer(text, safeContext, new ChatReplyReference(place.day(), Scope.VISIT, List.of(place)));
	}

	private static String memoText(Visit visit) {
		if (visit.memo() == null) {
			return "저장된 메모 없음";
		}
		return visit.memo().isEmpty() ? "빈 메모" : visit.memo();
	}

	private static String dayLabel(TripContext trip, LocalDate date) {
		if (date == null) {
			return "날짜 미지정";
		}
		if (trip.startDate() == null) {
			return date.toString();
		}
		long day = ChronoUnit.DAYS.between(trip.startDate(), date) + 1;
		return "Day " + day + " (" + date + ")";
	}

	private static String tripPeriod(TripContext trip) {
		return trip.startDate() == null || trip.endDate() == null ? "여행 날짜 미정"
			: trip.startDate() + " ~ " + trip.endDate();
	}

	private static ChatItineraryAnswer plain(String text) {
		return new ChatItineraryAnswer(text, text, null);
	}
}
