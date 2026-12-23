package com.njoytrip.application.chat;

import static com.njoytrip.application.chat.required.ChatBot.EvidenceField.*;
import static com.njoytrip.application.chat.required.ChatBot.FilterDecision.*;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.application.chat.required.ChatBot.EvidenceField;
import com.njoytrip.application.chat.required.ChatBot.FilterCandidate;
import com.njoytrip.application.chat.required.ChatBot.FilterDecision;
import com.njoytrip.application.chat.required.ChatBot.PlaceAssessment;
import com.njoytrip.domain.attraction.Attraction;

final class ChatPlaceFilter {

	private static final int BATCH_SIZE = 12;
	private static final int MAX_FIELD_LENGTH = 2_400;
	private static final Pattern PARKING_ONLY = Pattern.compile(
		"주차(?:장)?(?:이|가)?(?:가능(?:한|여부)?|있(?:는|음))?(?:장소|곳)?(?:만|들)?");

	private ChatPlaceFilter() {}

	static List<VerifiedPlace> assess(ChatBot bot, ChatContext context, InterpretedQuestion question, List<Attraction> places) {
		var candidates = places.stream().map(ChatPlaceFilter::candidate).toList();
		var results = new ArrayList<VerifiedPlace>(places.size());
		boolean parkingOnly = question.parkingRequired() && isParkingCondition(question.searchQuery())
			&& question.constraints().stream().allMatch(ChatPlaceFilter::isParkingCondition)
			&& question.preferences().isEmpty();
		for (int start = 0; start < candidates.size(); start += BATCH_SIZE) {
			int end = Math.min(start + BATCH_SIZE, candidates.size());
			var batch = candidates.subList(start, end);
			var toAssess = batch.stream().filter(candidate -> !parkingOnly || !candidate.facts().containsKey(PARKING)).toList();
			Map<Long, List<PlaceAssessment>> byId = toAssess.isEmpty() ? Map.of()
				: bot.assessPlaces(context, question, toAssess).stream().collect(Collectors.groupingBy(PlaceAssessment::attractionId));
			for (int i = start; i < end; i++) {
				var item = candidates.get(i);
				var checks = byId.getOrDefault(item.attractionId(), List.of());
				var assessment = checks.size() == 1 ? checks.getFirst() : null;
				var result = verify(places.get(i), item, question, assessment, parkingOnly);
				String reason = checks.size() > 1 ? "duplicate_model_assessment" : result.reason();
				ChatFollowUp.logFilterDecision(context, item.attractionId(),
					assessment == null ? null : assessment.decision(), result.decision(), reason);
				results.add(result);
			}
		}
		return List.copyOf(results);
	}

	private static VerifiedPlace verify(Attraction place, FilterCandidate candidate, InterpretedQuestion question,
		PlaceAssessment assessment, boolean parkingOnly) {
		var parking = candidate.facts().get(PARKING);
		if (question.parkingRequired() && "false".equals(parking)) {
			return new VerifiedPlace(place, DOES_NOT_MATCH, null, "parking_unavailable");
		}
		if (parkingOnly && "true".equals(parking)) {
			return new VerifiedPlace(place, MATCHES, null, "parking_confirmed");
		}
		if (assessment == null || assessment.decision() == null) {
			return new VerifiedPlace(place, UNKNOWN, null, "missing_model_assessment");
		}
		if (assessment.decision() == UNKNOWN) {
			return new VerifiedPlace(place, UNKNOWN, null, "model_unknown");
		}
		if (assessment.evidence() == null || assessment.evidence().isEmpty()) {
			return new VerifiedPlace(place, UNKNOWN, null, "missing_evidence");
		}
		boolean valid = assessment.evidence().stream().allMatch(evidence -> {
			var fact = candidate.facts().get(evidence.field());
			var quote = evidence.quote();
			return fact != null && quote != null && !quote.isBlank()
				&& (evidence.field() == PARKING ? fact.equals(quote.strip()) : fact.contains(quote.strip()));
		});
		return valid ? new VerifiedPlace(place, assessment.decision(), assessment.summary(), "evidence_verified")
			: new VerifiedPlace(place, UNKNOWN, null, "evidence_mismatch");
	}

	private static FilterCandidate candidate(Attraction place) {
		var facts = new EnumMap<EvidenceField, String>(EvidenceField.class);
		put(facts, DESCRIPTION, place.getDescription());
		put(facts, TYPE, place.getType().name());
		put(facts, ADDRESS, place.getAddress());
		var info = place.getOperatingInfo();
		if (info != null) {
			put(facts, OPERATING_HOURS, info.operatingHours());
			put(facts, CLOSED_DAYS, info.closedDays());
			put(facts, OPERATING_PERIOD, info.operatingPeriod());
			put(facts, RESERVATION, info.reservationGuide());
			put(facts, FEE, info.usageFee());
			put(facts, FACILITIES, info.facilities());
			put(facts, EVENT_START, info.eventStartDate());
			put(facts, EVENT_END, info.eventEndDate());
			put(facts, EVENT_PLACE, info.eventPlace());
			if (info.parkingAvailable() != null) {
				put(facts, PARKING, info.parkingAvailable().toString());
			}
		}
		return new FilterCandidate(place.getId(), place.getName(), Map.copyOf(facts));
	}

	private static void put(Map<EvidenceField, String> facts, EvidenceField field, String value) {
		if (value != null && !value.isBlank()) {
			facts.put(field, value.substring(0, Math.min(value.length(), MAX_FIELD_LENGTH)));
		}
	}

	private static boolean isParkingCondition(String text) {
		return text != null && PARKING_ONLY.matcher(TripVisitResolver.normalizedName(text)).matches();
	}

	record VerifiedPlace(Attraction place, FilterDecision decision, String summary, String reason) {}
}
