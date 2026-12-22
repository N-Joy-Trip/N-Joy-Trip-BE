package com.njoytrip.application.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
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
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.common.Image;
import org.springframework.test.util.ReflectionTestUtils;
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
		var candidates = List.of(place(1, "물빛전시관", "조용한 실내 전시", null));
		Consumer<String> onChunk = text -> {};
		given(finder.findCandidates(criteria)).willReturn(candidates);

		answers.stream(context, question, onChunk);

		then(bot).should().streamAnswer(eq(context), eq(question), eq(candidates), any());
	}

	@Test
	void buildsCardsOnlyForNamedGroundedRecommendationsInAnswerOrder() {
		var first = place(2, "솔빛전시관", "소개가 긴 전시관".repeat(40), "https://example.com/sol.jpg");
		var second = place(1, "물빛전시관", "조용한 실내 전시", null);
		var excluded = place(3, "열린전시관", "붐비는 곳", null);
		var duplicates = List.of(place(4, "같은 이름", null, null), place(5, "같은 이름", null, null));
		var candidates = List.of(second, first, excluded, duplicates.getFirst(), duplicates.getLast());
		Consumer<String> onChunk = text -> {};
		given(finder.findCandidates(criteria)).willReturn(candidates);
		willAnswer(call -> {
			Consumer<String> chunks = call.getArgument(3);
			chunks.accept("- **솔빛전시관** — 조용해요.\n");
			chunks.accept("물빛전시관 — 실내예요.\n같은 이름 — 모호해요.\n열린전시관은 추천하지 않아요.");
			return null;
		}).given(bot).streamAnswer(eq(context), eq(question), eq(candidates), any());

		var cards = answers.stream(context, question, onChunk);

		assertThat(cards).extracting(card -> card.attractionId()).containsExactly(2L, 1L);
		assertThat(cards.getFirst().imageUrl()).isEqualTo("https://example.com/sol.jpg");
		assertThat(cards.getFirst().evidence()).endsWith("…");
		assertThat(cards.getLast().evidence()).isEqualTo("조용한 실내 전시");
	}

	private Attraction place(long id, String name, String description, String image) {
		var attraction = Attraction.create(null, name, description, image == null ? null : new Image(image),
			AttractionType.CULTURAL_FACILITY, new Coordinate(38.2, 128.5), "속초시", new OperatingInfo(null, null, null, null));
		ReflectionTestUtils.setField(attraction, "id", id);
		return attraction;
	}

	@Test
	void skipsSearchAndAnswerModelForOffTopicQuestions() {
		var offTopic = new InterpretedQuestion(ChatIntent.OFF_TOPIC, null, null, null, null, false,
			List.of(), List.of(), false, null);
		var output = new StringBuilder();

		assertThat(answers.stream(context, offTopic, output::append)).isEmpty();
		assertThat(output.toString()).isEqualTo("여행과 관련된 질문을 해 주세요.");
		then(finder).shouldHaveNoInteractions();
		then(bot).shouldHaveNoInteractions();
	}

	@Test
	void skipsTheModelWithoutGroundingCandidates() {
		given(finder.findCandidates(criteria)).willReturn(List.of());

		answers.stream(context, question, text -> {});

		then(bot).shouldHaveNoInteractions();
	}
}
