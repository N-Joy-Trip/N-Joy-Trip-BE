package com.njoytrip.application.chat;

import java.util.List;

import com.njoytrip.domain.chat.ChatRecommendation;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;

public record ChatMessageFinished(long messageId, ChatMessageStatus status, String answer, Long proposalId,
	List<ChatRecommendation> recommendations) {

	public ChatMessageFinished(long messageId, ChatMessageStatus status, String answer, Long proposalId) {
		this(messageId, status, answer, proposalId, List.of());
	}

	public ChatMessageFinished(long messageId, ChatMessageStatus status, String answer) {
		this(messageId, status, answer, null);
	}
}
