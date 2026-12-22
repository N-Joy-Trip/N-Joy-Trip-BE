package com.njoytrip.adapter.webapi.chat.dto.response;

import java.time.LocalDateTime;
import java.util.List;

import com.njoytrip.domain.chat.ChatRecommendation;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;

public record MessageResponse(
	Long id,
	long roomId,
	String question,
	String answer,
	ChatMessageStatus status,
	LocalDateTime createdAt,
	Long proposalId,
	List<ChatRecommendation> recommendations
) {
}
