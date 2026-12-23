package com.njoytrip.application.chat;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
import com.njoytrip.domain.attraction.enums.AttractionType;

public record InterpretedQuestion(ChatIntent intent, String searchQuery, String region, AttractionType type,
	Integer targetDay, boolean parkingRequired, List<String> constraints, List<String> preferences,
	boolean needsClarification, String clarificationQuestion, Ranking ranking, List<String> placeNames, MoveRequest move, Integer visitOrder, LookupScope lookupScope, PlaceScope placeScope) {

	public InterpretedQuestion(ChatIntent intent, String searchQuery, String region, AttractionType type,
		Integer targetDay, boolean parkingRequired, List<String> constraints, List<String> preferences,
		boolean needsClarification, String clarificationQuestion) {
		this(intent, searchQuery, region, type, targetDay, parkingRequired, constraints, preferences,
			needsClarification, clarificationQuestion, null, List.of());
	}

	public InterpretedQuestion(ChatIntent intent, String searchQuery, String region, AttractionType type,
		Integer targetDay, boolean parkingRequired, List<String> constraints, List<String> preferences,
		boolean needsClarification, String clarificationQuestion, Ranking ranking) {
		this(intent, searchQuery, region, type, targetDay, parkingRequired, constraints, preferences,
			needsClarification, clarificationQuestion, ranking, List.of());
	}

	public InterpretedQuestion(ChatIntent intent, String searchQuery, String region, AttractionType type,
		Integer targetDay, boolean parkingRequired, List<String> constraints, List<String> preferences,
		boolean needsClarification, String clarificationQuestion, Ranking ranking, List<String> placeNames) {
		this(intent, searchQuery, region, type, targetDay, parkingRequired, constraints, preferences,
			needsClarification, clarificationQuestion, ranking, placeNames, null);
	}

	public InterpretedQuestion(ChatIntent intent, String searchQuery, String region, AttractionType type,
		Integer targetDay, boolean parkingRequired, List<String> constraints, List<String> preferences,
		boolean needsClarification, String clarificationQuestion, Ranking ranking, List<String> placeNames, MoveRequest move) {
		this(intent, searchQuery, region, type, targetDay, parkingRequired, constraints, preferences,
			needsClarification, clarificationQuestion, ranking, placeNames, move, null);
	}

	public InterpretedQuestion(ChatIntent intent, String searchQuery, String region, AttractionType type,
		Integer targetDay, boolean parkingRequired, List<String> constraints, List<String> preferences,
		boolean needsClarification, String clarificationQuestion, Ranking ranking, List<String> placeNames,
		MoveRequest move, Integer visitOrder) {
		this(intent, searchQuery, region, type, targetDay, parkingRequired, constraints, preferences,
			needsClarification, clarificationQuestion, ranking, placeNames, move, visitOrder, null);
	}

	public InterpretedQuestion(ChatIntent intent, String searchQuery, String region, AttractionType type,
		Integer targetDay, boolean parkingRequired, List<String> constraints, List<String> preferences,
		boolean needsClarification, String clarificationQuestion, Ranking ranking, List<String> placeNames,
		MoveRequest move, Integer visitOrder, LookupScope lookupScope) {
		this(intent, searchQuery, region, type, targetDay, parkingRequired, constraints, preferences,
			needsClarification, clarificationQuestion, ranking, placeNames, move, visitOrder, lookupScope, null);
	}

	InterpretedQuestion routePlaces(PlaceScope scope) {
		ChatIntent routed = scope == PlaceScope.SEARCH ? ChatIntent.RECOMMENDATION : ChatIntent.FILTER_PLACES;
		return new InterpretedQuestion(routed, searchQuery, region, type, targetDay, parkingRequired, constraints,
			preferences, needsClarification, clarificationQuestion, ranking, placeNames, move, visitOrder, lookupScope, scope);
	}

	public InterpretedQuestion {
		Objects.requireNonNull(intent);
		if (visitOrder != null && visitOrder < 1) {
			throw new IllegalArgumentException("방문 순서는 1부터 시작합니다.");
		}
		if (move != null && intent != ChatIntent.MODIFY_ITINERARY) {
			throw new IllegalArgumentException("날짜 이동은 일정 변경 의도에만 사용할 수 있습니다.");
		}
		constraints = List.copyOf(constraints);
		preferences = List.copyOf(preferences);
		placeNames = intent == ChatIntent.MODIFY_ITINERARY || intent == ChatIntent.CREATE_ITINERARY
			? placeNames.stream().map(String::strip).filter(name -> !name.isBlank()).distinct().limit(8).toList()
			: List.of();
		if (intent == ChatIntent.PLACE_INFO) {
			type = null;
		}
		if (type != null && !type.isSupported()) {
			throw new IllegalArgumentException("지원하지 않는 관광지 유형입니다.");
		}
		if (targetDay != null && targetDay < 1) {
			throw new IllegalArgumentException("여행 일차는 1부터 시작합니다.");
		}
		if (needsClarification != (clarificationQuestion != null && !clarificationQuestion.isBlank())) {
			throw new IllegalArgumentException("추가 질문 여부와 내용이 일치하지 않습니다.");
		}
		if (!needsClarification && intent != ChatIntent.OTHER && intent != ChatIntent.OFF_TOPIC && !intent.isItineraryLookup() && intent != ChatIntent.FILTER_PLACES && intent != ChatIntent.CHANGE_HISTORY
			&& move == null && !(intent == ChatIntent.MODIFY_ITINERARY && !placeNames.isEmpty()) && (searchQuery == null || searchQuery.isBlank())) {
			throw new IllegalArgumentException("검색 문장이 필요합니다.");
		}
	}

	public Optional<Criteria> toCriteria(int limit) {
		if (move != null || needsClarification || intent == ChatIntent.OTHER || intent == ChatIntent.OFF_TOPIC || intent.isItineraryLookup() || intent == ChatIntent.FILTER_PLACES || intent == ChatIntent.CHANGE_HISTORY
			|| searchQuery == null || searchQuery.isBlank()) {
			return Optional.empty();
		}
		Ranking searchRanking = intent == ChatIntent.PLACE_INFO
			? Ranking.PLACE_NAME : Objects.requireNonNullElse(ranking, Ranking.BALANCED);
		return Optional.of(new Criteria(searchQuery, region, type, limit, parkingRequired, searchRanking));
	}

	public enum LookupScope {
		TRIP, DAY, VISIT, ACTIVITY
	}

	public enum PlaceScope {
		SEARCH, ITINERARY, PREVIOUS_LIST
	}

	public record MoveRequest(Integer sourceDay, String placeReference, String contextPlaceReference, Integer sourceVisitOrder) {
		public MoveRequest {
			if ((sourceDay != null && sourceDay < 1) || (sourceVisitOrder != null && sourceVisitOrder < 1)) {
				throw new IllegalArgumentException("출발 일차와 방문 순서는 1부터 시작합니다.");
			}
			if (placeReference != null) {
				placeReference = placeReference.isBlank() ? null : placeReference.strip();
			}
		}
	}
}
