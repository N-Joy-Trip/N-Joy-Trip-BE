package com.njoytrip.application.chat.required;

import java.util.function.Consumer;

import com.njoytrip.application.chat.ChatContext;

public interface ChatBot {

	void streamAnswer(ChatContext context, Consumer<String> onChunk);
}
