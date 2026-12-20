package com.njoytrip.adapter.integration.chat;

import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.domain.chat.ChatMessage;

@Component
@ConditionalOnProperty(name = "chat.enabled", havingValue = "true")
public class MockTravelChatBot implements ChatBot {

	@Override
	public void streamAnswer(String question, List<ChatMessage> history, Consumer<String> onChunk) {
		for (String chunk : List.of("가까운 관광지끼리 ", "묶고, 운영시간과 ", "이동 시간을 확인해 ", "일정을 짜 보세요.")) {
			try {
				Thread.sleep(Duration.ofMillis(200));
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException("Mock answer interrupted", exception);
			}
			onChunk.accept(chunk);
		}
	}
}
