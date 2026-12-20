package com.njoytrip.application.chat.required;

import java.util.List;
import java.util.function.Consumer;

import com.njoytrip.domain.chat.ChatMessage;

public interface ChatBot {

	void streamAnswer(String question, List<ChatMessage> history, Consumer<String> onChunk);
}
