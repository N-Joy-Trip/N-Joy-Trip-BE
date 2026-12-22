package com.njoytrip.application.chat.required;

import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.InterpretedQuestion;

public interface ChatQuestionInterpreter {

	InterpretedQuestion interpret(ChatContext context);
}
