package com.njoytrip.application.chat.provider;

import com.njoytrip.application.chat.ChatMessageSlice;
import com.njoytrip.domain.chat.ChatMessage;

public interface ChatFinder {

	ChatMessageSlice findMessages(long memberId, long planId, long before, int size);

	ChatMessage findMessage(long memberId, long planId, long messageId);
}
