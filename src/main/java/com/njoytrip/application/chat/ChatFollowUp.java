package com.njoytrip.application.chat;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.njoytrip.application.chat.InterpretedQuestion.MoveRequest;
import com.njoytrip.application.chat.TripContext.Visit;
import com.njoytrip.domain.chat.ChatReplyReference;
import com.njoytrip.domain.chat.ChatReplyReference.Place;
import com.njoytrip.domain.chat.ChatReplyReference.Scope;

final class ChatFollowUp {

	private static final Logger LOG = LoggerFactory.getLogger("chat.interpretation.response");

	private static final String DAY_LABEL = "(?:\\bday\\s*([1-9]\\d{0,3})(?!\\d)|([1-9]\\d{0,3})\\s*일\\s*차|(첫|둘째|셋째|넷째|다섯째)\\s*날)";
	private static final Pattern DAY = Pattern.compile(DAY_LABEL, Pattern.CASE_INSENSITIVE);
	private static final Pattern SOURCE = Pattern.compile(DAY_LABEL + "\\s*(?:의|에서)", Pattern.CASE_INSENSITIVE);
	private static final Pattern DESTINATION = Pattern.compile(DAY_LABEL + "\\s*(?:으로|로)", Pattern.CASE_INSENSITIVE);

	private static final Pattern VISIT_ORDER = Pattern.compile(
		"(?:([1-9]\\d{0,3})\\s*번\\s*째|(첫|두|세|네|다섯|여섯|일곱|여덟|아홉|열)\\s*번\\s*째|(?<=\\s|^)첫(?=\\s*(?:방문|장소)))");
	private static final Pattern AFTER = Pattern.compile("다음|이후|그\\s*뒤|(?:방문|들른|갔다\\s*온)\\s*뒤");
	private static final Pattern POINTER = Pattern.compile("(?:이|그)\\s*(?:거|걸|것|곳|장소|방문)(?:을|를|은|는|이|가)?|여기|거기");

	private ChatFollowUp() {}

	static ChatReplyReference reference(ChatContext context) {
		var reply = context.previousReply();
		return reply == null ? new ChatReplyReference(null, Scope.PLACES, List.of()) : reply.reference();
	}

	static List<Visit> visits(ChatContext context, LocalDate date, String name, String contextName, Integer order) {
		var previous = reference(context);
		if (date == null && order != null && previous.day() != null && previous.scope() != Scope.FILTER_SOURCE) {
			if (order > previous.places().size()) {
				return List.of();
			}
			return currentVisits(context.trip(), List.of(previous.places().get(order - 1)));
		}
		if ((name == null || name.isBlank()) && order == null && hasOneVisit(previous)
			&& (contextName == null || previous.places().stream().anyMatch(place -> TripVisitResolver.normalizedName(place.name())
				.equals(TripVisitResolver.normalizedName(contextName))))) {
			return currentVisits(context.trip(), previous.places()).stream()
				.filter(visit -> date == null || date.equals(visit.visitDate())).toList();
		}
		return TripVisitResolver.find(context, date, name, contextName, order);
	}

	static List<Place> currentPlaces(ChatContext context) {
		return reference(context).places().stream().map(place -> {
			if (place.visitId() == null) {
				return place;
			}
			return currentVisits(context.trip(), List.of(place)).stream().findFirst()
				.map(visit -> visitReference(context.trip(), visit)).orElse(null);
		}).filter(Objects::nonNull).toList();
	}

	static Place visitReference(TripContext trip, Visit visit) {
		return new Place(visit.placeId(), visit.attractionId(), dayOf(trip, visit.visitDate()), visit.visitOrder(), visit.name());
	}

	static Integer dayOf(TripContext trip, LocalDate date) {
		if (date == null || trip.startDate() == null) {
			return null;
		}
		return Math.toIntExact(ChronoUnit.DAYS.between(trip.startDate(), date) + 1);
	}

	static Integer lookupDay(ChatContext context, InterpretedQuestion question) {
		Integer explicit = explicitDay(context.question(), DAY);
		return explicit == null ? question.targetDay() : explicit;
	}

	static LocalDate ordinalDate(ChatContext context, InterpretedQuestion question, LocalDate date, Integer order) {
		var previous = reference(context);
		if (order != null && explicitDay(context.question(), DAY) == null
			&& previous.day() != null && previous.scope() != Scope.FILTER_SOURCE && (question.targetDay() == null || previous.day().equals(question.targetDay()))) {
			return null;
		}
		return date;
	}

	static boolean isOrdinalLookup(ChatContext context) {
		return explicitVisitOrder(context.question()) != null && !AFTER.matcher(context.question()).find();
	}

	static Integer visitOrder(ChatContext context, InterpretedQuestion question) {
		Integer order = explicitVisitOrder(context.question());
		return order == null ? question.visitOrder() : order;
	}

	static MoveRequest moveRequest(ChatContext context, InterpretedQuestion question) {
		var request = question.move();
		Integer source = explicitDay(context.question(), SOURCE);
		Integer destination = explicitDay(context.question(), DESTINATION);
		Integer order = explicitVisitOrder(context.question());
		if (source != null && destination != null && order != null) {
			return new MoveRequest(source, null, null, order);
		}
		if (request != null && hasOneVisit(reference(context))
			&& (isPointer(request.placeReference()) || (request.placeReference() == null && isPointer(request.contextPlaceReference())))) {
			return new MoveRequest(request.sourceDay(), null, null, request.sourceVisitOrder());
		}
		return request;
	}

	private static Integer explicitVisitOrder(String question) {
		var matcher = VISIT_ORDER.matcher(question);
		if (!matcher.find()) {
			return null;
		}
		int order = matcher.group(1) != null ? Integer.parseInt(matcher.group(1)) : switch (Objects.toString(matcher.group(2), "첫")) {
			case "첫" -> 1;
			case "두" -> 2;
			case "세" -> 3;
			case "네" -> 4;
			case "다섯" -> 5;
			case "여섯" -> 6;
			case "일곱" -> 7;
			case "여덟" -> 8;
			case "아홉" -> 9;
			default -> 10;
		};
		return matcher.find() ? null : order;
	}

	static Integer sourceDay(ChatContext context, InterpretedQuestion.MoveRequest request) {
		Integer explicit = explicitDay(context.question(), SOURCE);
		if (explicit != null || request.placeReference() == null && hasOneVisit(reference(context))) {
			return explicit;
		}
		return request.sourceDay();
	}

	static Integer destinationDay(ChatContext context, InterpretedQuestion question) {
		Integer explicit = explicitDay(context.question(), DESTINATION);
		return explicit == null ? question.targetDay() : explicit;
	}

	static boolean isPointer(String reference) {
		return reference != null && POINTER.matcher(reference.strip()).matches();
	}

	static Integer explicitLookupDay(ChatContext context) {
		return explicitDay(context.question(), DAY);
	}

	static void logStage(ChatContext context, String stage, long started, int count) {
		LOG.debug("chat stage messageId={} stage={} elapsedMs={} count={}", context.messageId(), stage,
			java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started), count);
	}

	static void logResolution(ChatContext context, String operation, List<Visit> candidates, Long visitId,
		LocalDate destination, String reason) {
		if (LOG.isDebugEnabled()) {
			var previous = context.previousReply();
			LOG.debug("chat resolution messageId={} operation={} previousReplyId={} referenceVisitIds={} candidateVisitIds={} resolvedVisitId={} destination={} reason={}",
				context.messageId(), operation, previous == null ? null : previous.messageId(),
				reference(context).places().stream().map(Place::visitId).filter(Objects::nonNull).toList(),
				candidates.stream().map(Visit::placeId).toList(), visitId, destination, reason);
		}
	}

	static void logFilterScope(ChatContext context, Integer day, List<Place> places) {
		if (LOG.isDebugEnabled()) {
			var previous = context.previousReply();
			LOG.debug("chat filter scope messageId={} previousReplyId={} source={} day={} visitIds={} attractionIds={}",
				context.messageId(), previous == null ? null : previous.messageId(),
				day == null ? "previous_reply" : "current_itinerary", day,
				places.stream().map(Place::visitId).filter(Objects::nonNull).toList(),
				places.stream().map(Place::attractionId).distinct().toList());
		}
	}

	static void logFilterDecision(ChatContext context, long attractionId, Object modelDecision, Object decision, String reason) {
		LOG.debug("chat filter decision messageId={} attractionId={} modelDecision={} decision={} reason={}",
			context.messageId(), attractionId, modelDecision, decision, reason);
	}

	private static boolean hasOneVisit(ChatReplyReference reference) {
		return (reference.scope() == Scope.VISIT || reference.scope() == Scope.PLACES) && reference.places().size() == 1
			&& reference.places().getFirst().visitId() != null;
	}

	private static List<Visit> currentVisits(TripContext trip, List<Place> references) {
		return references.stream().map(place -> trip.visits().stream()
			.filter(visit -> Objects.equals(visit.placeId(), place.visitId()) && visit.attractionId() == place.attractionId())
			.findFirst().orElse(null)).filter(Objects::nonNull).toList();
	}

	private static Integer explicitDay(String question, Pattern pattern) {
		var matcher = pattern.matcher(question);
		if (!matcher.find()) {
			return null;
		}
		String number = matcher.group(1) == null ? matcher.group(2) : matcher.group(1);
		int day = number == null ? switch (matcher.group(3)) {
			case "첫" -> 1;
			case "둘째" -> 2;
			case "셋째" -> 3;
			case "넷째" -> 4;
			default -> 5;
		} : Integer.parseInt(number);
		return matcher.find() ? null : day;
	}
}
