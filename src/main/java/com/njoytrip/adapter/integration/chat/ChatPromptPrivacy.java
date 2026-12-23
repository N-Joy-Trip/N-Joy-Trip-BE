package com.njoytrip.adapter.integration.chat;

import java.util.List;
import java.util.regex.Pattern;

import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.ChatContext.ConversationTurn;
import com.njoytrip.application.chat.ChatContext.PreviousReply;
import com.njoytrip.domain.chat.ChatReplyReference;
import com.njoytrip.domain.chat.ChatReplyReference.Place;
import com.njoytrip.application.chat.TripContext;

final class ChatPromptPrivacy {

	private static final Pattern EMAIL = Pattern.compile("(?i)[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}");
	private static final Pattern RESIDENT_ID = Pattern.compile("(?<!\\d)\\d{6}[- ]?[1-8]\\d{6}(?!\\d)");
	private static final Pattern PHONE = Pattern.compile(
		"(?<!\\d)(?:\\+82[ .-]?(?:10|2|[3-6][1-5]|70)|0(?:1[016789]|2|[3-6][1-5]|70))[ .-]?\\d{3,4}[ .-]?\\d{4}(?!\\d)");
	private static final Pattern REFERENCE = Pattern.compile(
		"(?i)(예약\\s*번호|여권\\s*번호)\\h*[:：]?\\h*[a-z0-9][a-z0-9-]{5,19}(?![a-z0-9-])");
	private static final Pattern NAME = Pattern.compile("(이름|성명)\\h*[:：]\\h*[가-힣]{2,5}(?![가-힣])");

	private ChatPromptPrivacy() {
	}

	static ChatContext context(ChatContext context) {
		var trip = context.trip();
		var schedule = new TripContext(trip.planId(), redact(trip.title()), trip.startDate(), trip.endDate(),
			trip.visits(), trip.revision());
		return new ChatContext(context.messageId(), context.roomId(), redact(context.question()),
			turns(context.history()), redact(context.summary()), schedule, previousReply(context.previousReply()));
	}

	static ChatContext candidateContext(ChatContext context) {
		var safe = context(context);
		var trip = safe.trip();
		return new ChatContext(safe.messageId(), safe.roomId(), safe.question(), List.of(), null,
			new TripContext(trip.planId(), trip.title(), trip.startDate(), trip.endDate(), List.of(), trip.revision()));
	}

	private static PreviousReply previousReply(PreviousReply previous) {
		if (previous == null) {
			return null;
		}
		var reference = previous.reference();
		var places = reference.places().stream().map(place -> new Place(place.visitId(), place.attractionId(),
			place.day(), place.visitOrder(), redact(place.name()))).toList();
		return new PreviousReply(previous.messageId(), new ChatReplyReference(reference.day(), reference.scope(), places, reference.search() == null ? null
			: new ChatReplyReference.Search(redact(reference.search().region()), redact(reference.search().nearbyPlace()), reference.search().type())));
	}

	static List<ConversationTurn> turns(List<ConversationTurn> turns) {
		return turns.stream().map(turn -> new ConversationTurn(redact(turn.question()), redact(turn.answer()))).toList();
	}

	static String redact(String text) {
		if (text == null) {
			return null;
		}
		String masked = EMAIL.matcher(text).replaceAll("[이메일 가림]");
		masked = RESIDENT_ID.matcher(masked).replaceAll("[주민등록번호 가림]");
		masked = PHONE.matcher(masked).replaceAll("[전화번호 가림]");
		masked = REFERENCE.matcher(masked).replaceAll("$1 [가림]");
		return NAME.matcher(masked).replaceAll("$1: [가림]");
	}
}
