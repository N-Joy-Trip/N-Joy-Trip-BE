package com.njoytrip.application.chat.required;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.InterpretedQuestion;
import com.njoytrip.domain.attraction.Attraction;

public interface TripProposalGenerator {

	List<SuggestedVisit> generate(ChatContext context, InterpretedQuestion question, List<Attraction> candidates);

	record SuggestedVisit(Long sourcePlaceId, long attractionId, LocalDate visitDate, LocalTime startTime,
		LocalTime endTime, int visitOrder, String reason, boolean revisit) {}
}
