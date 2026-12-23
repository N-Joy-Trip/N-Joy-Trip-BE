package com.njoytrip.application.chat;

import static com.njoytrip.application.chat.ChatIntent.CREATE_ITINERARY;
import static com.njoytrip.application.chat.ChatIntent.MODIFY_ITINERARY;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
import com.njoytrip.application.attraction.provider.AttractionVisitValidator;
import com.njoytrip.application.chat.required.TripProposalGenerator;
import com.njoytrip.application.chat.required.TripProposalGenerator.ResolvedMove;
import com.njoytrip.application.chat.required.TripProposalGenerator.SuggestedVisit;
import com.njoytrip.application.chat.required.TripProposalGenerator.Suggestion;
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
		var moveRequest = question.intent() == MODIFY_ITINERARY ? ChatFollowUp.moveRequest(context, question) : null;
		if (question.needsClarification() && moveRequest == null) {
			return Optional.of(new Result(question.clarificationQuestion(), null));
		}
		var trip = context.trip();
		if (trip.startDate() == null || trip.endDate() == null) {
			return Optional.of(new Result("여행 시작일과 종료일을 먼저 정해 주세요.", null));
		}
		try {
			if (moveRequest != null) {
				return Optional.of(moveExistingVisit(context, question, moveRequest));
			}
			var candidates = candidates(question);
			if (candidates.isEmpty() && trip.visits().isEmpty()) {
				return Optional.of(new Result("조건에 맞는 관광지를 찾지 못했어요. 지역이나 유형을 바꿔 주세요.", null));
			}
			try {
				return Optional.of(new Result(null, generate(context, question, candidates)));
			} catch (UnavailableCandidate failure) {
				return Optional.of(retryWithoutCandidate(context, question, candidates, failure));
			}
		} catch (InvalidProposal exception) {
			return Optional.of(new Result(exception.getMessage(), null));
		}
	}

	private Result moveExistingVisit(ChatContext context, InterpretedQuestion question, InterpretedQuestion.MoveRequest request) {
		var trip = context.trip();
		var targetDay = ChatFollowUp.destinationDay(context, question);
		if (targetDay == null) {
			ChatFollowUp.logResolution(context, "move", List.of(), null, null, "destination_missing");
			throw new InvalidProposal("몇 일차로 옮길까요?");
		}
		LocalDate destination = null;
		var sourceDay = ChatFollowUp.sourceDay(context, request);
		LocalDate sourceDate;
		try {
			destination = dateForDay(trip, targetDay);
			sourceDate = sourceDay == null ? null : dateForDay(trip, sourceDay);
		} catch (InvalidProposal invalidDay) {
			ChatFollowUp.logResolution(context, "move", List.of(), null, destination,
				destination == null ? "destination_outside_trip" : "source_outside_trip");
			throw invalidDay;
		}
		var matches = ChatFollowUp.visits(context, sourceDate, request.placeReference(),
			request.contextPlaceReference(), request.sourceVisitOrder());
		if (matches.isEmpty()) {
			ChatFollowUp.logResolution(context, "move", matches, null, destination, "source_visit_not_found");
			String scope = sourceDay == null ? "현재 일정" : "Day" + sourceDay + " 일정";
			throw new InvalidProposal(scope + "에서 옮길 방문을 찾지 못했어요. 일정에 표시된 장소명을 알려 주세요.");
		}
		if (matches.size() > 1) {
			ChatFollowUp.logResolution(context, "move", matches, null, destination, "ambiguous_source_visit");
			String labels = matches.stream().limit(5).map(visit -> TripVisitResolver.visitLabel(trip, visit)).collect(Collectors.joining(", "));
			throw new InvalidProposal("어느 방문을 옮길까요? " + labels);
		}
		var source = matches.getFirst();
		if (destination.equals(source.visitDate())) {
			ChatFollowUp.logResolution(context, "move", matches, source.placeId(), destination, "already_on_destination");
			throw new InvalidProposal(source.name() + "은 이미 Day" + targetDay + " 일정에 있어요. 어느 날로 옮길까요?");
		}

		ChatFollowUp.logResolution(context, "move", matches, source.placeId(), destination, "target_resolved");
		var move = new ResolvedMove(source.placeId(), destination);
		var suggestion = generator.generate(context, question, List.of(), move);
		var moved = suggestion.visits().stream().filter(visit -> Objects.equals(visit.sourcePlaceId(), move.placeId())).toList();
		if (moved.size() != 1 || !destination.equals(moved.getFirst().visitDate()) || !suggestion.removedPlaceIds().isEmpty()) {
			ChatFollowUp.logResolution(context, "move", matches, source.placeId(), destination, "generated_move_mismatch");
			throw new InvalidProposal(INVALID_PROPOSAL);
		}
		var draft = validate(trip, List.of(), new Suggestion(moved, List.of()));
		String message = source.name() + " 방문을 Day " + targetDay + "로 옮기는 제안을 만들었어요.";
		return new Result(message, draft);
	}

	private static LocalDate dateForDay(TripContext trip, int day) {
		if (day > ChronoUnit.DAYS.between(trip.startDate(), trip.endDate()) + 1) {
			throw new InvalidProposal("여행 기간에 포함된 일차를 알려 주세요.");
		}
		return trip.startDate().plusDays(day - 1L);
	}

	private Draft generate(ChatContext context, InterpretedQuestion question, List<Attraction> candidates) {
		var draft = validate(context.trip(), candidates, generator.generate(context, question, candidates, null));
		var included = draft.after().stream().map(Visit::name).map(TripVisitResolver::normalizedName)
			.collect(Collectors.toSet());
		if (!question.placeNames().stream().map(TripVisitResolver::normalizedName).allMatch(included::contains)) {
			throw new InvalidProposal("요청한 장소를 모두 넣을 수 있는 일정을 확인하지 못했어요. 방문 날짜나 시간대를 바꿔 주세요.");
		}
		return draft;
	}

	private Result retryWithoutCandidate(ChatContext context, InterpretedQuestion question, List<Attraction> candidates,
		UnavailableCandidate failure) {
		if (question.placeNames().stream().map(TripVisitResolver::normalizedName)
			.anyMatch(TripVisitResolver.normalizedName(failure.name)::equals)) {
			return new Result(failure.getMessage() + " 방문 날짜나 시간을 바꿀까요?", null);
		}
		var alternatives = candidates.stream().filter(place -> place.getId() != failure.attractionId).toList();
		if (!alternatives.isEmpty()) {
			try {
				var draft = generate(context, question, alternatives);
				if (draft.after().stream().anyMatch(visit -> visit.sourcePlaceId() == null)) {
					return new Result(null, draft);
				}
			} catch (UnavailableCandidate otherFailure) {
				alternatives = alternatives.stream().filter(place -> place.getId() != otherFailure.attractionId).toList();
			} catch (InvalidProposal invalid) {
				// Search candidates can still be shown without confirming a visit.
			}
		}
		String names = alternatives.stream().map(Attraction::getName).distinct().limit(3).collect(Collectors.joining(", "));
		String next = names.isEmpty() ? " 남은 후보가 없어요. 날짜나 지역을 바꿔 찾아볼까요?"
			: " 다른 후보는 " + names + "이에요. 운영정보 확인이 필요하며, 일정에는 반영하지 않았어요.";
		return new Result(failure.getMessage() + next, null);
	}

	private List<Attraction> candidates(InterpretedQuestion question) {
		var candidates = new LinkedHashMap<Long, Attraction>();
		for (String name : question.placeNames()) {
			var criteria = new Criteria(name, question.region(), null, 6, question.parkingRequired(), Ranking.PLACE_NAME);
			var matches = attractions.findCandidates(criteria).stream()
				.filter(attraction -> TripVisitResolver.normalizedName(attraction.getName()).equals(TripVisitResolver.normalizedName(name)))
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

	private Draft validate(TripContext trip, List<Attraction> candidates, Suggestion response) {
		var suggestions = response.visits();
		var removedIds = new HashSet<>(response.removedPlaceIds());
		if ((suggestions.isEmpty() && removedIds.isEmpty()) || suggestions.size() > MAX_VISITS
			|| removedIds.size() != response.removedPlaceIds().size() || removedIds.size() > MAX_VISITS) {
			throw new InvalidProposal(INVALID_PROPOSAL);
		}
		var existing = trip.visits().stream().map(v -> new Visit(v.placeId(), v.attractionId(), v.name(),
			v.visitDate(), null, null, v.visitOrder(), v.memo(), null)).toList();
		var existingById = existing.stream().collect(Collectors.toMap(Visit::sourcePlaceId, Function.identity()));
		if (!existingById.keySet().containsAll(removedIds)
			|| suggestions.stream().anyMatch(visit -> removedIds.contains(visit.sourcePlaceId()))) {
			throw new InvalidProposal(INVALID_PROPOSAL);
		}
		var candidateNames = candidates.stream().collect(Collectors.toMap(Attraction::getId, Attraction::getName));
		var retainedAttractions = existing.stream().filter(v -> !removedIds.contains(v.sourcePlaceId()))
			.map(Visit::attractionId).collect(Collectors.toSet());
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
		existing.stream().filter(visit -> !usedSourceIds.contains(visit.sourcePlaceId())
			&& !removedIds.contains(visit.sourcePlaceId())).forEach(after::add);
		return new Draft(existing, normalizeOrder(after), Set.copyOf(removedIds));
	}

	private static List<Visit> normalizeOrder(List<Visit> visits) {
		// The model's positions take precedence on ties. Unspecified visits keep their relative order.
		visits.sort(Comparator.comparing(Visit::visitDate, Comparator.nullsLast(Comparator.naturalOrder()))
			.thenComparingInt(Visit::visitOrder));
		var nextOrders = new HashMap<LocalDate, Integer>();
		return visits.stream().map(visit -> new Visit(visit.sourcePlaceId(), visit.attractionId(), visit.name(),
			visit.visitDate(), visit.startTime(), visit.endTime(), nextOrders.merge(visit.visitDate(), 1, Integer::sum),
			visit.memo(), visit.reason())).toList();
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
		boolean untimed = start == null && end == null;
		boolean sameDate = source != null && Objects.equals(source.visitDate(), date);
		boolean movedToDifferentDay = source != null && !sameDate;
		boolean existingUntimedVisitOnSameDate = sameDate && untimed;
		if (date == null || date.isBefore(trip.startDate()) || date.isAfter(trip.endDate())) {
			if (date == null && existingUntimedVisitOnSameDate) {
				return;
			}
			throw new InvalidProposal(INVALID_PROPOSAL);
		}
		if (existingUntimedVisitOnSameDate) {
			return;
		}
		var previous = previousEnd.get(date);
		boolean dateOnlyMove = movedToDifferentDay && untimed;
		if (!dateOnlyMove && (start == null || end == null || !start.isBefore(end)
			|| (previous != null && start.isBefore(previous)))) {
			throw new InvalidProposal(INVALID_PROPOSAL);
		}
		VisitAvailability result;
		try {
			result = dateOnlyMove ? availability.validateDay(suggestion.attractionId(), date)
				: availability.validate(suggestion.attractionId(), date, start, end);
		} catch (BusinessException exception) {
			throw new InvalidProposal(INVALID_PROPOSAL);
		}
		boolean allowUnconfirmedMove = result == VisitAvailability.NEEDS_CONFIRMATION && movedToDifferentDay;
		if (result == VisitAvailability.NEEDS_CONFIRMATION && !allowUnconfirmedMove) {
			String message = name + "의 운영정보를 확인해야 해요.";
			if (source == null) {
				throw new UnavailableCandidate(suggestion.attractionId(), name, message);
			}
			throw new InvalidProposal(message + " 방문 날짜나 시간을 바꿔 주세요.");
		}
		if (!result.canSchedule() && !allowUnconfirmedMove) {
			String message = name + "에 해당 시간에 방문할 수 없어요.";
			if (source == null) {
				throw new UnavailableCandidate(suggestion.attractionId(), name, message);
			}
			throw new InvalidProposal(message + " 시간을 바꿔 다시 요청해 주세요.");
		}
		if (!dateOnlyMove) {
			previousEnd.put(date, end);
		}
	}

	record Draft(List<Visit> before, List<Visit> after, Set<Long> removedPlaceIds) {
		Draft(List<Visit> before, List<Visit> after) {
			this(before, after, Set.of());
		}
	}

	record Result(String message, Draft draft) {}

	private record Position(LocalDate date, int order) {}

	private static final class UnavailableCandidate extends InvalidProposal {
		private final long attractionId;
		private final String name;

		private UnavailableCandidate(long attractionId, String name, String message) {
			super(message);
			this.attractionId = attractionId;
			this.name = name;
		}
	}

	private static class InvalidProposal extends RuntimeException {
		private InvalidProposal(String message) {
			super(message);
		}
	}
}
