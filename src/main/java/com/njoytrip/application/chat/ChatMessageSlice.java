package com.njoytrip.application.chat;

import java.util.List;

import com.njoytrip.domain.chat.ChatMessage;

public record ChatMessageSlice(List<ChatMessage> content, Long nextCursor, boolean hasNext) {
}
