package com.njoytrip.application.chat.provider;

import com.njoytrip.domain.chat.ChatMessage;

public interface ChatSender {

	ChatMessage send(long memberId, long planId, String question);
}
