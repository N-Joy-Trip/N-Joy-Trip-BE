package com.njoytrip.application.chat.required;

import java.util.List;
import java.util.function.Consumer;

import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.InterpretedQuestion;
import com.njoytrip.domain.attraction.Attraction;

public interface ChatBot {

	void streamAnswer(ChatContext context, InterpretedQuestion question, List<Attraction> places, Consumer<String> onChunk);
}
