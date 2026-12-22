package com.njoytrip.application.chat;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.Semaphore;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@ConditionalOnProperty(name = "chat.enabled", havingValue = "true")
public class ChatWorker {

	private static final int MAX_ATTEMPTS = 3;
	private static final int LEASE_SECONDS = 120;
	private static final int HISTORY_SIZE = 5;

	private final ChatMessageWorkRepository work;
	private final ChatBot bot;
	private final ApplicationEventPublisher events;
	private final TaskExecutor answers;
	private final Semaphore slots;
	private final Timer queueWait;

	public ChatWorker(ChatMessageWorkRepository work, ChatBot bot, ApplicationEventPublisher events,
		@Qualifier("chatAnswerExecutor") TaskExecutor answers, MeterRegistry meterRegistry,
		@Value("${chat.worker-concurrency:8}") int concurrency) {
		this.work = work;
		this.bot = bot;
		this.events = events;
		this.answers = answers;
		this.slots = new Semaphore(concurrency);
		this.queueWait = Timer.builder("chat.worker.queue.wait")
			.description("Time from chat message acceptance to the first worker attempt")
			.publishPercentileHistogram()
			.register(meterRegistry);
	}

	@Scheduled(fixedDelayString = "${chat.poll-interval}", initialDelayString = "${chat.poll-interval}",
		scheduler = "chatScheduler")
	void processDueMessages() {
		work.failExpired(MAX_ATTEMPTS);
		int available = slots.availablePermits();
		if (available == 0) {
			return;
		}
		for (long id : work.findDue(MAX_ATTEMPTS, PageRequest.of(0, available))) {
			slots.acquireUninterruptibly();
			try {
				answers.execute(() -> {
					try {
						process(id);
					} finally {
						slots.release();
					}
				});
			} catch (TaskRejectedException exception) {
				slots.release();
				log.warn("Chat answer task could not be scheduled: messageId={}", id, exception);
			}
		}
	}

	private void process(long id) {
		LocalDateTime startedAt = LocalDateTime.now();
		int attempt = work.claim(id, LEASE_SECONDS, MAX_ATTEMPTS);
		if (attempt > 0) {
			work.findById(id).ifPresent(message -> {
				if (attempt == 1) {
					queueWait.record(Duration.between(message.getCreatedAt(), startedAt));
				}
				process(message, attempt);
			});
		}
	}

	private void process(ChatMessage message, int attempt) {
		long id = message.getId();
		var answer = new StringBuilder();
		try {
			var history = work.findRecentCompleted(message.getRoomId(), id, PageRequest.of(0, HISTORY_SIZE));
			bot.streamAnswer(message.getQuestion(), history.reversed(), chunk -> {
				if (!chunk.isEmpty()) {
					answer.append(chunk);
					events.publishEvent(new ChatMessageProgress(id, attempt, answer.toString()));
				}
			});
		} catch (RuntimeException exception) {
			ChatMessageStatus status = attempt == MAX_ATTEMPTS ? ChatMessageStatus.FAILED : ChatMessageStatus.PENDING;
			if (work.recordFailure(id, attempt, status, attempt) > 0) {
				if (status == ChatMessageStatus.FAILED) {
					events.publishEvent(new ChatMessageFinished(id, status, null));
				} else {
					events.publishEvent(new ChatMessageProgress(id, attempt, ""));
				}
			}
			log.warn("Chat answer generation failed: messageId={}, attempt={}, status={}", id, attempt, status, exception);
			return;
		}
		String completedAnswer = answer.toString();
		if (work.complete(id, attempt, completedAnswer) > 0) {
			events.publishEvent(new ChatMessageFinished(id, ChatMessageStatus.COMPLETED, completedAnswer));
		}
	}
}
