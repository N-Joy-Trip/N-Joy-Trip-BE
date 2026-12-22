package com.njoytrip.application.chat;

import java.util.List;

public record ChatContext(long messageId, long roomId, String question, List<ConversationTurn> history,
	String summary, TripContext trip) {

	public ChatContext {
		history = List.copyOf(history);
	}

	public record ConversationTurn(String question, String answer) {}
}
