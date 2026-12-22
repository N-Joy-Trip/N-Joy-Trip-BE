package com.njoytrip.application.chat;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.domain.attraction.Attraction;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "chat.enabled", havingValue = "true")
class ChatAnswerService {

	private static final int CANDIDATE_LIMIT = 6;

	private final Optional<AttractionCandidateFinder> attractions;
	private final ChatBot bot;

	void stream(ChatContext context, InterpretedQuestion question, Consumer<String> onChunk) {
		if (question.needsClarification()) {
			onChunk.accept(question.clarificationQuestion());
			return;
		}
		var criteria = question.toCriteria(CANDIDATE_LIMIT);
		List<Attraction> places = List.of();
		if (criteria.isPresent()) {
			if (attractions.isEmpty()) {
				onChunk.accept("지금은 관광지 검색을 이용할 수 없어요. 잠시 후 다시 질문해 주세요.");
				return;
			}
			places = attractions.orElseThrow().findCandidates(criteria.orElseThrow());
			if (places.isEmpty()) {
				onChunk.accept("조건에 맞는 장소를 찾지 못했어요. 지역이나 원하는 장소 유형을 바꿔 볼까요?");
				return;
			}
		}
		bot.streamAnswer(context, question, places, onChunk);
	}
}
