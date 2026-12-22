package com.njoytrip.application.chat.required;

import java.util.List;

import com.njoytrip.application.chat.ChatContext.ConversationTurn;

public interface ChatSummarizer {

	String summarize(String previousSummary, List<ConversationTurn> turns);
}
