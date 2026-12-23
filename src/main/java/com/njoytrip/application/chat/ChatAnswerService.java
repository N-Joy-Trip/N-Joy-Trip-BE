package com.njoytrip.application.chat;

import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.application.chat.InterpretedQuestion.PlaceScope;
import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.application.chat.required.ChatBot.FilterDecision;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.chat.ChatRecommendation;
import com.njoytrip.domain.chat.ChatReplyReference;
import com.njoytrip.domain.chat.ChatReplyReference.Place;
import com.njoytrip.domain.chat.ChatReplyReference.Scope;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "chat.enabled", havingValue = "true")
class ChatAnswerService {

	private static final int CANDIDATE_LIMIT = 6;
	private static final int RECOMMENDATION_CANDIDATE_LIMIT = 10;

	private final Optional<AttractionCandidateFinder> attractions;
	private final ChatBot bot;
	private final AttractionRepository attractionRepository;
	private final ChatHistoryAnswer history;

	Answer stream(ChatContext context, InterpretedQuestion request, Consumer<String> onChunk) {
		var question = ChatQuestionRouting.places(context, request);
		if (question.intent() == ChatIntent.OFF_TOPIC) {
			onChunk.accept("여행과 관련된 질문을 해 주세요.");
			return new Answer(List.of(), null, null);
		}
		if (question.intent() == ChatIntent.CHANGE_HISTORY) {
			onChunk.accept(history.answer(context, question));
			return new Answer(List.of(), null, null);
		}
		var activity = ChatActivityLookup.answer(context, question);
		if (activity.isPresent()) {
			var answer = activity.orElseThrow();
			onChunk.accept(answer.text());
			return new Answer(List.of(), answer.contextText(), answer.reference());
		}
		if (question.intent().isItineraryLookup()) {
			var itinerary = ChatItineraryAnswer.resolve(context, question);
			onChunk.accept(itinerary.text());
			return new Answer(List.of(), itinerary.contextText(), itinerary.reference());
		}
		if (question.intent() == ChatIntent.FILTER_PLACES) {
			return filterPlaces(context, question, onChunk);
		}
		if (question.needsClarification()) {
			onChunk.accept(question.clarificationQuestion());
			return new Answer(List.of(), null, null);
		}
		int candidateLimit = question.intent() == ChatIntent.RECOMMENDATION
			? RECOMMENDATION_CANDIDATE_LIMIT : CANDIDATE_LIMIT;
		var criteria = question.toCriteria(candidateLimit);
		List<Attraction> places = List.of();
		if (criteria.isPresent()) {
			if (attractions.isEmpty()) {
				onChunk.accept("지금은 관광지 검색을 이용할 수 없어요. 잠시 후 다시 질문해 주세요.");
				return new Answer(List.of(), null, null);
			}
			places = attractions.orElseThrow().findCandidates(criteria.orElseThrow());
			if (places.isEmpty()) {
				onChunk.accept("조건에 맞는 장소를 찾지 못했어요. 지역이나 원하는 장소 유형을 바꿔 볼까요?");
				return new Answer(List.of(), null, null);
			}
		}
		if (question.intent() != ChatIntent.RECOMMENDATION) {
			bot.streamAnswer(context, question, places, onChunk);
			return new Answer(List.of(), null, null);
		}
		var recommendations = recommendations(context, question, places);
		if (recommendations.isEmpty()) {
			onChunk.accept("조건에 맞는 추천 장소를 찾지 못했어요.");
			return new Answer(List.of(), null, null);
		}
		onChunk.accept(question.targetDay() == null ? "추천 장소를 골랐어요." : "Day " + question.targetDay() + " 추천 장소예요.");
		var references = recommendations.stream()
			.map(place -> new Place(null, place.attractionId(), question.targetDay(), null, place.name())).toList();
		return new Answer(recommendations, null, new ChatReplyReference(question.targetDay(), Scope.PLACES, references));
	}

	private Answer filterPlaces(ChatContext context, InterpretedQuestion question, Consumer<String> onChunk) {
		var scope = ChatQuestionRouting.filterScope(context, question);
		var day = scope == PlaceScope.ITINERARY ? ChatFollowUp.lookupDay(context, question) : null;
		if (scope == PlaceScope.ITINERARY && day == null) {
			onChunk.accept("몇 일차의 일정에서 골라볼까요?");
			return new Answer(List.of(), null, null);
		}
		var trip = context.trip();
		List<Place> previous;
		if (day == null) {
			previous = ChatFollowUp.currentPlaces(context);
		} else {
			if (trip.startDate() == null || trip.endDate() == null
				|| day > ChronoUnit.DAYS.between(trip.startDate(), trip.endDate()) + 1) {
				ChatFollowUp.logFilterScope(context, day, List.of());
				onChunk.accept("여행 기간에 포함된 일차를 알려 주세요.");
				return new Answer(List.of(), null, null);
			}
			var date = trip.startDate().plusDays(day - 1L);
			previous = trip.visits().stream().filter(visit -> date.equals(visit.visitDate()))
				.sorted(Comparator.comparingInt(TripContext.Visit::visitOrder).thenComparingLong(TripContext.Visit::placeId))
				.map(visit -> ChatFollowUp.visitReference(trip, visit)).toList();
		}
		ChatFollowUp.logFilterScope(context, day, previous);
		if (previous.isEmpty()) {
			onChunk.accept(day == null ? "어떤 장소 목록에서 골라볼까요?" : "Day " + day + "에 저장된 방문 장소가 없어요.");
			return new Answer(List.of(), null, null);
		}
		if (question.searchQuery() == null || question.searchQuery().isBlank()) {
			onChunk.accept("목록에서 어떤 조건에 맞는 장소를 찾을까요?");
			return new Answer(List.of(), null, null);
		}
		var byId = attractionRepository.findAllByIdIn(previous.stream().map(Place::attractionId).distinct().toList()).stream()
			.collect(Collectors.toMap(Attraction::getId, Function.identity()));
		var places = previous.stream().map(Place::attractionId).distinct().map(byId::get)
			.filter(Objects::nonNull).toList();
		Integer scopeDay = day == null ? ChatFollowUp.reference(context).day() : day;
		var assessed = ChatPlaceFilter.assess(bot, context, question, places);
		var cards = assessed.stream().filter(item -> item.decision() == FilterDecision.MATCHES)
			.map(item -> recommendation(item.place(), item.summary())).toList();
		long unknown = assessed.stream().filter(item -> item.decision() == FilterDecision.UNKNOWN).count();
		unknown += previous.stream().map(Place::attractionId).distinct().count() - places.size();
		if (cards.isEmpty()) {
			String answer = unknown == 0 ? (day == null ? "앞서 보여드린 목록" : "Day " + day + " 일정") + "에는 조건에 맞는 장소가 없어요."
				: "조건을 충족한다고 확인된 장소는 없어요. " + unknown + "곳은 자료가 부족해 판단하지 못했어요.";
			onChunk.accept(answer);
			return new Answer(List.of(), null, new ChatReplyReference(scopeDay, Scope.FILTER_SOURCE, previous));
		}
		String answer = (day == null ? "앞서 보여드린 목록" : "Day " + day + " 일정") + "에서 조건에 맞는 장소예요.";
		if (unknown > 0) {
			answer += " " + unknown + "곳은 자료가 부족해 판단하지 못했어요.";
		}
		onChunk.accept(answer);
		var references = cards.stream().map(card -> {
			var matches = previous.stream().filter(place -> place.attractionId() == card.attractionId()).toList();
			return matches.size() == 1 ? matches.getFirst() : new Place(null, card.attractionId(), null, null, card.name());
		}).toList();
		return new Answer(cards, null, new ChatReplyReference(scopeDay, Scope.PLACES, references));
	}

	private List<ChatRecommendation> recommendations(ChatContext context, InterpretedQuestion question, List<Attraction> places) {
		if (places.isEmpty()) {
			return List.of();
		}
		Map<Long, Attraction> byId = places.stream().collect(Collectors.toMap(Attraction::getId, Function.identity()));
		var usedIds = new HashSet<Long>();
		return bot.recommend(context, question, places).stream()
			.filter(place -> byId.containsKey(place.attractionId()) && usedIds.add(place.attractionId()))
			.limit(4)
			.map(place -> recommendation(byId.get(place.attractionId()), place.summary()))
			.toList();
	}

	record Answer(List<ChatRecommendation> recommendations, String itineraryContext, ChatReplyReference reference) {}

	private ChatRecommendation recommendation(Attraction place, String summary) {
		var coordinate = place.getCoordinate();
		var image = place.getImage();
		return new ChatRecommendation(place.getId(), place.getName(), place.getAddress(),
			image == null ? null : image.url(), place.getType(), coordinate.latitude(), coordinate.longitude(),
			normalizeSummary(summary));
	}

	private String normalizeSummary(String summary) {
		if (summary == null || summary.isBlank()) {
			return null;
		}
		String text = summary.strip().replaceAll("\\s+", " ");
		return text.codePointCount(0, text.length()) <= 120 ? text : null;
	}
}
