package com.njoytrip.application.chat.provider;

import com.njoytrip.application.chat.ChatContext;

public interface ChatContextFinder {

	ChatContext findContext(long messageId);
}
