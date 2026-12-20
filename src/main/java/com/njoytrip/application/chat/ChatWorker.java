package com.njoytrip.application.chat;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "chat.enabled", havingValue = "true")
public class ChatWorker {

	private static final int MAX_ATTEMPTS = 3;
	private static final int LEASE_SECONDS = 120;
	private static final int BATCH_SIZE = 20;
	private static final int HISTORY_SIZE = 5;

	private final ChatMessageWorkRepository work;
	private final ChatBot bot;

	@Scheduled(fixedDelayString = "${chat.poll-interval}", initialDelayString = "${chat.poll-interval}",
		scheduler = "chatScheduler")
	void processDueMessages() {
		work.failExpired(MAX_ATTEMPTS);
		for (long id : work.findDue(MAX_ATTEMPTS, PageRequest.of(0, BATCH_SIZE))) {
			int attempt = work.claim(id, LEASE_SECONDS, MAX_ATTEMPTS);
			if (attempt > 0) {
				work.findById(id).ifPresent(message -> process(message, attempt));
			}
		}
	}

	private void process(ChatMessage message, int attempt) {
		long id = message.getId();
		var answer = new StringBuilder();
		try {
			var history = work.findRecentCompleted(message.getRoomId(), id, PageRequest.of(0, HISTORY_SIZE));
			bot.streamAnswer(message.getQuestion(), history.reversed(), answer::append);
		} catch (RuntimeException exception) {
			ChatMessageStatus status = attempt == MAX_ATTEMPTS ? ChatMessageStatus.FAILED : ChatMessageStatus.PENDING;
			work.recordFailure(id, attempt, status, attempt);
			log.warn("Chat answer generation failed: messageId={}, attempt={}, status={}", id, attempt, status, exception);
			return;
		}
		work.complete(id, attempt, answer.toString());
	}
}
