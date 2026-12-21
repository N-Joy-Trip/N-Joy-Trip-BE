package com.njoytrip.adapter.integration.chat;

import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.domain.chat.ChatMessage;

@Component
@ConditionalOnProperty(name = "chat.enabled", havingValue = "true")
public class MockTravelChatBot implements ChatBot {

	private final Duration firstChunkDelay;

	public MockTravelChatBot(@Value("${chat.mock.first-chunk-delay:2s}") Duration firstChunkDelay) {
		this.firstChunkDelay = firstChunkDelay;
	}

	@Override
	public void streamAnswer(String question, List<ChatMessage> history, Consumer<String> onChunk) {
		List<String> chunks = List.of("가까운 관광지끼리 ", "묶고, 운영시간과 ", "이동 시간을 확인해 ", "일정을 짜 보세요.");
		for (int i = 0; i < chunks.size(); i++) {
			Duration delay = Duration.ofMillis(200);
			if (i == 0) {
				delay = firstChunkDelay;
			}
			pause(delay);
			onChunk.accept(chunks.get(i));
		}
	}

	private void pause(Duration delay) {
		try {
			Thread.sleep(delay);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Mock answer interrupted", exception);
		}
	}
}
