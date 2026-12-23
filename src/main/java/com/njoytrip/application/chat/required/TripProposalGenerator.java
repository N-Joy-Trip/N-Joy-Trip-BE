package com.njoytrip.application.chat.required;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.InterpretedQuestion;
import com.njoytrip.domain.attraction.Attraction;

public interface TripProposalGenerator {

	Suggestion generate(ChatContext context, InterpretedQuestion question, List<Attraction> candidates, ResolvedMove move);

	record ResolvedMove(long placeId, LocalDate destination) {}

	record Suggestion(List<SuggestedVisit> visits, List<Long> removedPlaceIds) {}

	record SuggestedVisit(Long sourcePlaceId, long attractionId, LocalDate visitDate, LocalTime startTime,
		LocalTime endTime, int visitOrder, String reason, boolean revisit) {}
}
