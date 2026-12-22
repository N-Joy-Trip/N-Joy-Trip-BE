package com.njoytrip.application.chat;

import static com.njoytrip.application.chat.ChatIntent.CREATE_ITINERARY;
import static com.njoytrip.application.chat.ChatIntent.MODIFY_ITINERARY;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
import com.njoytrip.application.attraction.provider.AttractionVisitValidator;
import com.njoytrip.application.chat.required.TripProposalGenerator;
import com.njoytrip.application.chat.required.TripProposalGenerator.SuggestedVisit;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.VisitAvailability;
import com.njoytrip.domain.trip.TripProposalPlace.Visit;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "chat.proposal.enabled", havingValue = "true")
class ChatTripProposal {

	static final int MAX_VISITS = 50;
	private static final int CANDIDATE_LIMIT = 15;
	private static final Comparator<SuggestedVisit> VISIT_ORDER = Comparator
		.comparing(SuggestedVisit::visitDate, Comparator.nullsLast(Comparator.naturalOrder()))
		.thenComparingInt(SuggestedVisit::visitOrder);
	private static final String INVALID_PROPOSAL = "조건에 맞는 일정을 만들지 못했어요. 방문 날짜나 장소 조건을 바꿔 다시 요청해 주세요.";

	private final AttractionCandidateFinder attractions;
	private final AttractionVisitValidator availability;
	private final TripProposalGenerator generator;

	Optional<Result> propose(ChatContext context, InterpretedQuestion question) {
		if (question.intent() != CREATE_ITINERARY && question.intent() != MODIFY_ITINERARY) {
			return Optional.empty();
		}
		if (question.needsClarification()) {
			return Optional.of(new Result(question.clarificationQuestion(), null));
		}
		var trip = context.trip();
		if (trip.startDate() == null || trip.endDate() == null) {
			return Optional.of(new Result("여행 시작일과 종료일을 먼저 정해 주세요.", null));
		}
		try {
			var candidates = candidates(question);
			if (candidates.isEmpty() && trip.visits().isEmpty()) {
				return Optional.of(new Result("조건에 맞는 관광지를 찾지 못했어요. 지역이나 유형을 바꿔 주세요.", null));
			}
			var draft = validate(trip, candidates, generator.generate(context, question, candidates));
			var included = draft.after().stream().map(Visit::name).map(ChatTripProposal::normalizedName)
				.collect(Collectors.toSet());
			if (!question.placeNames().stream().map(ChatTripProposal::normalizedName).allMatch(included::contains)) {
				throw new InvalidProposal("요청한 장소를 모두 넣을 수 있는 일정을 확인하지 못했어요. 방문 날짜나 시간대를 바꿔 주세요.");
			}
			return Optional.of(new Result(null, draft));
		} catch (InvalidProposal exception) {
			return Optional.of(new Result(exception.getMessage(), null));
		}
	}

	private List<Attraction> candidates(InterpretedQuestion question) {
		var candidates = new LinkedHashMap<Long, Attraction>();
		for (String name : question.placeNames()) {
			var criteria = new Criteria(name, question.region(), null, 6, question.parkingRequired(), Ranking.PLACE_NAME);
			var matches = attractions.findCandidates(criteria).stream()
				.filter(attraction -> normalizedName(attraction.getName()).equals(normalizedName(name)))
				.toList();
			if (matches.size() != 1) {
				throw new InvalidProposal("‘" + name + "’의 위치를 특정하지 못했어요. 지역이나 정식 장소명을 알려 주세요.");
			}
			var match = matches.getFirst();
			candidates.putIfAbsent(match.getId(), match);
		}
		question.toCriteria(CANDIDATE_LIMIT).ifPresent(criteria -> attractions.findCandidates(criteria)
			.forEach(place -> candidates.putIfAbsent(place.getId(), place)));
		return candidates.values().stream().limit(CANDIDATE_LIMIT).toList();
	}

	private static String normalizedName(String name) {
		return Normalizer.normalize(name, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
	}

	private Draft validate(TripContext trip, List<Attraction> candidates, List<SuggestedVisit> suggestions) {
		if (suggestions.isEmpty() || suggestions.size() > MAX_VISITS) {
			throw new InvalidProposal(INVALID_PROPOSAL);
		}
		var existing = trip.visits().stream().map(v -> new Visit(v.placeId(), v.attractionId(), v.name(),
			v.visitDate(), null, null, v.visitOrder(), v.memo(), null)).toList();
		var existingById = existing.stream().collect(Collectors.toMap(Visit::sourcePlaceId, Function.identity()));
		var candidateNames = candidates.stream().collect(Collectors.toMap(Attraction::getId, Attraction::getName));
		var retainedAttractions = suggestions.stream().filter(v -> existingById.containsKey(v.sourcePlaceId()))
			.map(SuggestedVisit::attractionId).collect(Collectors.toSet());
		var newAttractions = new HashSet<Long>();
		var usedSourceIds = new HashSet<Long>();
		var positions = new HashSet<Position>();
		var previousEnd = new HashMap<LocalDate, LocalTime>();
		var after = new ArrayList<Visit>();

		for (var suggestion : suggestions.stream().sorted(VISIT_ORDER).toList()) {
			var source = existingById.get(suggestion.sourcePlaceId());
			String name = validateIdentity(suggestion, source, candidateNames, usedSourceIds);
			if (source == null) {
				boolean firstVisit = newAttractions.add(suggestion.attractionId());
				if ((!firstVisit || retainedAttractions.contains(suggestion.attractionId())) && !suggestion.revisit()) {
					throw new InvalidProposal(INVALID_PROPOSAL);
				}
			}
			var date = suggestion.visitDate();
			if (!positions.add(new Position(date, suggestion.visitOrder()))) {
				throw new InvalidProposal(INVALID_PROPOSAL);
			}
			validateTime(trip, suggestion, source, name, previousEnd);
			after.add(new Visit(suggestion.sourcePlaceId(), suggestion.attractionId(), name, date, suggestion.startTime(),
				suggestion.endTime(), suggestion.visitOrder(), source == null ? null : source.memo(), suggestion.reason().strip()));
		}
		return new Draft(existing, List.copyOf(after));
	}

	private String validateIdentity(SuggestedVisit suggestion, Visit source, Map<Long, String> candidates,
		HashSet<Long> usedSourceIds) {
		if (suggestion.visitOrder() < 1 || suggestion.reason() == null || suggestion.reason().isBlank()
			|| suggestion.reason().length() > 500) {
			throw new InvalidProposal(INVALID_PROPOSAL);
		}
		if (suggestion.sourcePlaceId() == null) {
			var name = candidates.get(suggestion.attractionId());
			if (name == null) {
				throw new InvalidProposal(INVALID_PROPOSAL);
			}
			return name;
		}
		if (source == null || source.attractionId() != suggestion.attractionId() || !usedSourceIds.add(source.sourcePlaceId())) {
			throw new InvalidProposal(INVALID_PROPOSAL);
		}
		return source.name();
	}

	private void validateTime(TripContext trip, SuggestedVisit suggestion, Visit source, String name,
		Map<LocalDate, LocalTime> previousEnd) {
		var date = suggestion.visitDate();
		var start = suggestion.startTime();
		var end = suggestion.endTime();
		boolean unchanged = source != null && Objects.equals(source.visitDate(), date)
			&& source.visitOrder() == suggestion.visitOrder() && start == null && end == null;
		if (date == null || date.isBefore(trip.startDate()) || date.isAfter(trip.endDate())) {
			if (date == null && unchanged) {
				return;
			}
			throw new InvalidProposal(INVALID_PROPOSAL);
		}
		if (unchanged) {
			return;
		}
		var previous = previousEnd.get(date);
		if (start == null || end == null || !start.isBefore(end) || (previous != null && start.isBefore(previous))) {
			throw new InvalidProposal(INVALID_PROPOSAL);
		}
		VisitAvailability result;
		try {
			result = availability.validate(suggestion.attractionId(), date, start, end);
		} catch (BusinessException exception) {
			throw new InvalidProposal(INVALID_PROPOSAL);
		}
		if (result == VisitAvailability.NEEDS_CONFIRMATION) {
			throw new InvalidProposal(name + "의 운영정보를 확인해야 해요. 다른 장소나 조건으로 다시 요청해 주세요.");
		}
		if (!result.canSchedule()) {
			throw new InvalidProposal(name + "에 해당 시간에 방문할 수 없어요. 시간을 바꿔 다시 요청해 주세요.");
		}
		previousEnd.put(date, end);
	}

	record Draft(List<Visit> before, List<Visit> after) {}

	record Result(String message, Draft draft) {}

	private record Position(LocalDate date, int order) {}

	private static final class InvalidProposal extends RuntimeException {
		private InvalidProposal(String message) {
			super(message);
		}
	}
}
