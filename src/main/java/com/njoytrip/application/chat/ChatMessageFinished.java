package com.njoytrip.application.chat;

import com.njoytrip.domain.chat.enums.ChatMessageStatus;

public record ChatMessageFinished(long messageId, ChatMessageStatus status, String answer, Long proposalId) {

	public ChatMessageFinished(long messageId, ChatMessageStatus status, String answer) {
		this(messageId, status, answer, null);
	}
}
