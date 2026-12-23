package com.njoytrip.application.chat;

import java.util.List;

import com.njoytrip.domain.chat.ChatReplyReference;

public record ChatContext(long messageId, long roomId, String question, List<ConversationTurn> history,
	String summary, TripContext trip, PreviousReply previousReply) {

	public ChatContext(long messageId, long roomId, String question, List<ConversationTurn> history,
		String summary, TripContext trip) {
		this(messageId, roomId, question, history, summary, trip, null);
	}

	public ChatContext {
		history = List.copyOf(history);
	}

	public record ConversationTurn(String question, String answer) {}

	public record PreviousReply(long messageId, ChatReplyReference reference) {}
}
