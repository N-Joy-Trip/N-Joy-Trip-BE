package com.njoytrip.application.chat.required;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.InterpretedQuestion;
import com.njoytrip.domain.attraction.Attraction;

public interface ChatBot {

	void streamAnswer(ChatContext context, InterpretedQuestion question, List<Attraction> places, Consumer<String> onChunk);

	List<RecommendedPlace> recommend(ChatContext context, InterpretedQuestion question, List<Attraction> places);

	List<PlaceAssessment> assessPlaces(ChatContext context, InterpretedQuestion question, List<FilterCandidate> candidates);

	record FilterCandidate(long attractionId, String name, Map<EvidenceField, String> facts) {}

	record PlaceAssessment(long attractionId, FilterDecision decision, List<Evidence> evidence, String summary) {}

	record Evidence(EvidenceField field, String quote) {}

	enum FilterDecision { MATCHES, DOES_NOT_MATCH, UNKNOWN }

	enum EvidenceField {
		DESCRIPTION, TYPE, ADDRESS, OPERATING_HOURS, CLOSED_DAYS, PARKING, OPERATING_PERIOD,
		RESERVATION, FEE, FACILITIES, EVENT_START, EVENT_END, EVENT_PLACE
	}

	record RecommendedPlace(long attractionId, String summary) {}
}
