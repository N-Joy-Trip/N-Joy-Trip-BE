package com.njoytrip.adapter.webapi.chat.dto;

import com.njoytrip.adapter.webapi.chat.dto.response.MessageResponse;
import com.njoytrip.domain.chat.ChatMessage;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ChatMapper {

	public static MessageResponse toMessageResponse(ChatMessage message) {
		return new MessageResponse(message.getId(), message.getRoomId(), message.getQuestion(),
			message.getAnswer(), message.getStatus(), message.getCreatedAt(), message.getProposalId(), message.getRecommendations());
	}
}
