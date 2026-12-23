package com.njoytrip.application.chat;

import java.util.List;
import java.util.regex.Pattern;

import com.njoytrip.application.chat.InterpretedQuestion.PlaceScope;

final class ChatQuestionRouting {

	private static final Pattern DISCOVERY = Pattern.compile("추천|찾아|갈\\s*만한|들를\\s*만한");
	private static final Pattern PREVIOUS_LIST = Pattern.compile("(?:이|그)\\s*중|(?:이|그|위)\\s*목록(?:의)?\\s*(?:중|에서|안)");
	private static final Pattern SAVED_ITINERARY = Pattern.compile("(?:일정|코스)(?:의)?\\s*(?:중|에서|안)");
	private static final Pattern RESTRICTED_SCOPE = Pattern.compile(
		"(?:이|그|위)\\s*(?:중|목록|장소들)|(?:일정|코스|목록|방문지)(?:의)?\\s*(?:중|에서|안)|저장(?:된|해\\s*둔)|이미\\s*(?:고른|정한)");
	private static final Pattern COMPLETED_CHANGE = Pattern.compile("(?:옮겼|바꿨|이동했|변경했|추가했|삭제했|뺐)(?:던|던가|지|더라|어|나요|습니까|는지)");
	private static final Pattern NEW_CHANGE = Pattern.compile("(?:옮겨|바꿔|이동해|변경해|추가해|삭제해|빼)\\s*(?:줘|줄래|주세요)|옮기자|바꾸자");

	private ChatQuestionRouting() {}

	static InterpretedQuestion resolve(ChatContext context, InterpretedQuestion question) {
		return places(context, readOnlyHistory(context, question));
	}

	static InterpretedQuestion readOnlyHistory(ChatContext context, InterpretedQuestion question) {
		if (question.intent() != ChatIntent.MODIFY_ITINERARY || !COMPLETED_CHANGE.matcher(context.question()).find()
			|| NEW_CHANGE.matcher(context.question()).find()) {
			return question;
		}
		var move = question.move();
		String name = move == null ? null : move.placeReference();
		return new InterpretedQuestion(ChatIntent.CHANGE_HISTORY, name, null, null, null, false, List.of(),
			List.of(), false, null);
	}

	static InterpretedQuestion places(ChatContext context, InterpretedQuestion question) {
		if (question.intent() != ChatIntent.RECOMMENDATION && question.intent() != ChatIntent.FILTER_PLACES) {
			return question;
		}
		if (PREVIOUS_LIST.matcher(context.question()).find()
			&& (question.intent() != ChatIntent.FILTER_PLACES || filterScope(context, question) != PlaceScope.PREVIOUS_LIST)) {
			return question.routePlaces(PlaceScope.PREVIOUS_LIST);
		}
		if (SAVED_ITINERARY.matcher(context.question()).find() && question.placeScope() != PlaceScope.ITINERARY
			&& (question.intent() != ChatIntent.FILTER_PLACES || question.placeScope() != null)) {
			return question.routePlaces(PlaceScope.ITINERARY);
		}
		boolean restricted = RESTRICTED_SCOPE.matcher(context.question()).find();
		if (question.intent() == ChatIntent.FILTER_PLACES && !question.needsClarification() && !restricted
			&& question.searchQuery() != null && !question.searchQuery().isBlank() && DISCOVERY.matcher(context.question()).find()) {
			return question.routePlaces(PlaceScope.SEARCH);
		}
		if ((question.placeScope() == PlaceScope.SEARCH && question.intent() == ChatIntent.FILTER_PLACES)
			|| ((question.placeScope() == PlaceScope.ITINERARY || question.placeScope() == PlaceScope.PREVIOUS_LIST)
				&& question.intent() == ChatIntent.RECOMMENDATION)) {
			return question.routePlaces(question.placeScope());
		}
		return question;
	}

	static PlaceScope filterScope(ChatContext context, InterpretedQuestion question) {
		if (question.placeScope() != null) {
			return question.placeScope();
		}
		return ChatFollowUp.explicitLookupDay(context) == null ? PlaceScope.PREVIOUS_LIST : PlaceScope.ITINERARY;
	}
}
