package com.njoytrip.application.chat;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.jspecify.annotations.Nullable;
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

import io.micrometer.core.instrument.Counter;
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
	private static final int EXPIRED_BATCH_SIZE = 100;
	private static final int SQS_RECOVERY_GRACE_SECONDS = 30;

	private final ChatMessageWorkRepository work;
	private final ChatBot bot;
	private final ApplicationEventPublisher events;
	private final TaskExecutor answers;
	private final TaskExecutor dispatcher;
	private final int concurrency;
	private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();
	private final AtomicBoolean refillPending = new AtomicBoolean();
	private final Timer queueWait;
	private final Timer firstChunk;
	private final Counter sqsStarts;
	private final Counter databaseStarts;

	@Value("${chat.sqs.enabled:false}")
	private boolean sqsEnabled;

	public ChatWorker(ChatMessageWorkRepository work, ChatBot bot, ApplicationEventPublisher events,
		@Qualifier("chatAnswerExecutor") TaskExecutor answers, @Qualifier("chatScheduler") TaskExecutor dispatcher,
		MeterRegistry meterRegistry,
		@Value("${chat.worker-concurrency:8}") int concurrency) {
		this.work = work;
		this.bot = bot;
		this.events = events;
		this.answers = answers;
		this.dispatcher = dispatcher;
		this.concurrency = concurrency;
		this.sqsStarts = meterRegistry.counter("chat.worker.started", "source", "sqs");
		this.databaseStarts = meterRegistry.counter("chat.worker.started", "source", "database");
		this.queueWait = Timer.builder("chat.worker.queue.wait")
			.description("Time from chat message acceptance to the first worker attempt")
			.publishPercentileHistogram()
			.register(meterRegistry);
		this.firstChunk = Timer.builder("chat.worker.first.chunk")
			.description("Time from the first worker attempt through publication of its first answer chunk")
			.publishPercentileHistogram()
			.serviceLevelObjectives(Duration.ofSeconds(2), Duration.ofMillis(2025), Duration.ofMillis(2050),
				Duration.ofMillis(2075), Duration.ofMillis(2100), Duration.ofMillis(2200))
			.register(meterRegistry);
	}

	@Scheduled(fixedDelayString = "${chat.poll-interval}", initialDelayString = "${chat.poll-interval}",
		scheduler = "chatScheduler")
	void processDueMessages() {
		// Read candidates without locking the dispatch index, then update each row by primary key.
		for (long id : work.findExpiredIds(MAX_ATTEMPTS, PageRequest.of(0, EXPIRED_BATCH_SIZE))) {
			work.failExpired(id, MAX_ATTEMPTS);
		}
		dispatchDueMessages();
	}

	// The scheduled poll and completion callbacks use the same single-threaded dispatcher.
	private void dispatchDueMessages() {
		int available = availableSlots();
		if (available == 0) {
			return;
		}
		int recoveryGrace = sqsEnabled ? SQS_RECOVERY_GRACE_SECONDS : 0;
		for (long id : work.findDue(MAX_ATTEMPTS, -recoveryGrace, PageRequest.of(0, concurrency))) {
			if (submit(id, null) && --available == 0) {
				return;
			}
		}
	}

	public int availableSlots() {
		return concurrency - inFlight.size();
	}

	public void submitQueued(long id, Runnable acknowledge) {
		dispatcher.execute(() -> {
			if (availableSlots() > 0) {
				submit(id, acknowledge);
			}
		});
	}

	private boolean submit(long id, @Nullable Runnable acknowledge) {
		if (!inFlight.add(id)) {
			return false;
		}
		try {
			answers.execute(() -> answer(id, acknowledge));
			return true;
		} catch (TaskRejectedException exception) {
			inFlight.remove(id);
			log.warn("Chat answer task could not be scheduled: messageId={}", id, exception);
			return false;
		}
	}

	private void answer(long id, @Nullable Runnable acknowledge) {
		boolean processed = false;
		try {
			processed = process(id, acknowledge != null ? sqsStarts : databaseStarts);
			if (acknowledge != null) {
				acknowledge.run();
			}
		} finally {
			inFlight.remove(id);
			if (processed && !sqsEnabled) {
				requestRefill();
			}
		}
	}

	private void requestRefill() {
		if (!refillPending.compareAndSet(false, true)) {
			return;
		}
		try {
			dispatcher.execute(() -> {
				refillPending.set(false);
				dispatchDueMessages();
			});
		} catch (TaskRejectedException exception) {
			refillPending.set(false);
			log.debug("Chat dispatcher rejected the refill request", exception);
		}
	}

	private boolean process(long id, Counter dispatchCounter) {
		long startedNanos = System.nanoTime();
		LocalDateTime startedAt = LocalDateTime.now();
		int attempt = work.claim(id, LEASE_SECONDS, MAX_ATTEMPTS);
		if (attempt == 0) {
			return false;
		}
		var message = work.findById(id);
		if (message.isEmpty()) {
			return false;
		}
		dispatchCounter.increment();
		if (attempt == 1) {
			queueWait.record(Duration.between(message.get().getCreatedAt(), startedAt));
		}
		process(message.get(), attempt, startedNanos);
		return true;
	}

	private void process(ChatMessage message, int attempt, long startedNanos) {
		long id = message.getId();
		var answer = new StringBuilder();
		try {
			var history = work.findRecentCompleted(message.getRoomId(), id, PageRequest.of(0, HISTORY_SIZE));
			bot.streamAnswer(message.getQuestion(), history.reversed(), chunk -> {
				if (!chunk.isEmpty()) {
					boolean first = answer.isEmpty();
					answer.append(chunk);
					events.publishEvent(new ChatMessageProgress(id, attempt, answer.toString()));
					if (first && attempt == 1) {
						firstChunk.record(System.nanoTime() - startedNanos, TimeUnit.NANOSECONDS);
					}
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
