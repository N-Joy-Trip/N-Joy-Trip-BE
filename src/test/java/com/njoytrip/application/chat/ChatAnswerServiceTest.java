package com.njoytrip.application.chat;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.enums.AttractionType;

class ChatAnswerServiceTest {

	private final ChatContext context = new ChatContext(1, 2, "속초 실내 전시 추천해줘", List.of(), null, null);
	private final InterpretedQuestion question = new InterpretedQuestion(ChatIntent.RECOMMENDATION, "실내 전시",
		"속초", AttractionType.CULTURAL_FACILITY, null, true, List.of("실내"), List.of(), false, null, Ranking.SEMANTIC);
	private final Criteria criteria = new Criteria("실내 전시", "속초", AttractionType.CULTURAL_FACILITY, 6, true,
		Ranking.SEMANTIC);
	private final AttractionCandidateFinder finder = mock(AttractionCandidateFinder.class);
	private final ChatBot bot = mock(ChatBot.class);
	private final ChatAnswerService answers = new ChatAnswerService(Optional.of(finder), bot);

	@Test
	void sendsRankedCandidatesAndOriginalQuestionToTheModel() {
		var candidates = List.of(mock(Attraction.class));
		Consumer<String> onChunk = text -> {};
		given(finder.findCandidates(criteria)).willReturn(candidates);

		answers.stream(context, question, onChunk);

		then(bot).should().streamAnswer(context, question, candidates, onChunk);
	}

	@Test
	void skipsTheModelWithoutGroundingCandidates() {
		given(finder.findCandidates(criteria)).willReturn(List.of());

		answers.stream(context, question, text -> {});

		then(bot).shouldHaveNoInteractions();
	}
}
