package com.njoytrip.application.chat;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.chat.ChatRecommendation;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "chat.enabled", havingValue = "true")
class ChatAnswerService {

	private static final int CANDIDATE_LIMIT = 6;

	private final Optional<AttractionCandidateFinder> attractions;
	private final ChatBot bot;

	List<ChatRecommendation> stream(ChatContext context, InterpretedQuestion question, Consumer<String> onChunk) {
		if (question.intent() == ChatIntent.OFF_TOPIC) {
			onChunk.accept("여행과 관련된 질문을 해 주세요.");
			return List.of();
		}
		if (question.needsClarification()) {
			onChunk.accept(question.clarificationQuestion());
			return List.of();
		}
		var criteria = question.toCriteria(CANDIDATE_LIMIT);
		List<Attraction> places = List.of();
		if (criteria.isPresent()) {
			if (attractions.isEmpty()) {
				onChunk.accept("지금은 관광지 검색을 이용할 수 없어요. 잠시 후 다시 질문해 주세요.");
				return List.of();
			}
			places = attractions.orElseThrow().findCandidates(criteria.orElseThrow());
			if (places.isEmpty()) {
				onChunk.accept("조건에 맞는 장소를 찾지 못했어요. 지역이나 원하는 장소 유형을 바꿔 볼까요?");
				return List.of();
			}
		}
		if (question.intent() != ChatIntent.RECOMMENDATION) {
			bot.streamAnswer(context, question, places, onChunk);
			return List.of();
		}
		var answer = new StringBuilder();
		bot.streamAnswer(context, question, places, chunk -> {
			answer.append(chunk);
			onChunk.accept(chunk);
		});
		return recommendations(places, answer.toString());
	}

	private List<ChatRecommendation> recommendations(List<Attraction> places, String answer) {
		var names = places.stream().collect(Collectors.groupingBy(Attraction::getName, Collectors.counting()));
		return places.stream()
			.filter(place -> names.get(place.getName()) == 1)
			.map(place -> new Mention(place, headingPosition(place.getName(), answer)))
			.filter(mention -> mention.position() >= 0)
			.sorted(Comparator.comparingInt(Mention::position))
			.limit(4)
			.map(mention -> recommendation(mention.place()))
			.toList();
	}

	private int headingPosition(String name, String answer) {
		var heading = Pattern.compile("^\\h*(?:[-*]\\h+|\\d+[.)]\\h+)?(?:\\*\\*)?"
			+ Pattern.quote(name) + "(?:\\*\\*)?\\h*(?:[-–—:].*)?$", Pattern.MULTILINE);
		var match = heading.matcher(answer);
		return match.find() ? match.start() : -1;
	}

	private record Mention(Attraction place, int position) {
	}

	private ChatRecommendation recommendation(Attraction place) {
		var coordinate = place.getCoordinate();
		var image = place.getImage();
		return new ChatRecommendation(place.getId(), place.getName(), place.getAddress(),
			image == null ? null : image.url(), place.getType(), coordinate.latitude(), coordinate.longitude(),
			evidence(place.getDescription()));
	}

	private String evidence(String description) {
		if (description == null || description.isBlank()) {
			return null;
		}
		String text = description.strip().replaceAll("\\s+", " ");
		if (text.codePointCount(0, text.length()) <= 200) {
			return text;
		}
		return text.substring(0, text.offsetByCodePoints(0, 200)).stripTrailing() + "…";
	}
}
