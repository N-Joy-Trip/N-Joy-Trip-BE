package com.njoytrip.application.chat;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Supplier;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.njoytrip.application.chat.provider.ChatContextFinder;
import com.njoytrip.application.chat.required.ChatQuestionInterpreter;
import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.ChatRecommendation;
import com.njoytrip.domain.chat.ChatReplyReference;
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
	private static final int EXPIRED_BATCH_SIZE = 100;

	private final ChatMessageWorkRepository work;
	private final ChatContextFinder contexts;
	private final ChatQuestionInterpreter interpreter;
	private final ChatAnswerService answerService;
	private final Optional<ChatTripProposal> proposals;
	private final ChatProposalCompletion proposalCompletion;
	private final ApplicationEventPublisher events;
	private final TaskExecutor answers;
	private final TaskExecutor dispatcher;
	private final int concurrency;
	private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();
	private final AtomicBoolean refillPending = new AtomicBoolean();
	private final MeterRegistry meters;
	private final Timer queueWait;
	private final Timer firstChunk;

	public ChatWorker(ChatMessageWorkRepository work, ChatContextFinder contexts, ChatQuestionInterpreter interpreter,
		ChatAnswerService answerService,
		ApplicationEventPublisher events, Optional<ChatTripProposal> proposals, ChatProposalCompletion proposalCompletion,
		@Qualifier("chatAnswerExecutor") TaskExecutor answers, @Qualifier("chatScheduler") TaskExecutor dispatcher,
		MeterRegistry meterRegistry,
		@Value("${chat.worker-concurrency:8}") int concurrency) {
		this.work = work;
		this.contexts = contexts;
		this.proposals = proposals;
		this.proposalCompletion = proposalCompletion;
		this.interpreter = interpreter;
		this.answerService = answerService;
		this.events = events;
		this.answers = answers;
		this.dispatcher = dispatcher;
		this.concurrency = concurrency;
		this.meters = meterRegistry;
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
		int available = concurrency - inFlight.size();
		if (available == 0) {
			return;
		}
		for (long id : work.findDue(MAX_ATTEMPTS, PageRequest.of(0, concurrency))) {
			if (!inFlight.add(id)) {
				continue;
			}
			try {
				answers.execute(() -> answer(id));
			} catch (TaskRejectedException exception) {
				inFlight.remove(id);
				log.warn("Chat answer task could not be scheduled: messageId={}", id, exception);
				return;
			}
			if (--available == 0) {
				return;
			}
		}
	}

	private void answer(long id) {
		boolean processed = false;
		try {
			processed = process(id);
		} finally {
			inFlight.remove(id);
			if (processed) {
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

	private boolean process(long id) {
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
		if (attempt == 1) {
			queueWait.record(Duration.between(message.get().getCreatedAt(), startedAt));
		}
		process(message.get(), attempt, startedNanos);
		return true;
	}

	private void process(ChatMessage message, int attempt, long startedNanos) {
		long id = message.getId();
		var answer = new StringBuilder();
		List<ChatRecommendation> recommendations = List.of();
		String itineraryContext = null;
		ChatReplyReference reference = null;
		boolean memoAnswer;
		try {
			var context = timed(id, "context", () -> contexts.findContext(id));
			var question = timed(id, "interpret", () -> ChatQuestionRouting.resolve(context, interpreter.interpret(context)));
			memoAnswer = question.intent() == ChatIntent.VISIT_MEMO;
			var proposal = timed(id, "proposal", () -> proposals.flatMap(service -> service.propose(context, question)).orElse(null));
			if (proposal != null && proposal.draft() != null) {
				proposalCompletion.complete(context, attempt, proposal.draft(), proposal.message()).ifPresent(events::publishEvent);
				return;
			}
			if (proposal == null) {
				var result = timed(id, "answer", () -> streamAnswer(id, attempt, context, question, answer, startedNanos));
				recommendations = result.recommendations();
				itineraryContext = result.itineraryContext();
				reference = result.reference();
			} else {
				answer.append(proposal.message());
			}
			if (answer.isEmpty() || (!memoAnswer && answer.toString().isBlank())) {
				throw new IllegalStateException("여행 답변이 비어 있습니다.");
			}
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
		int updated = recommendations.isEmpty() ? work.complete(id, attempt, completedAnswer, memoAnswer, itineraryContext, reference)
			: work.completeWithRecommendations(id, attempt, completedAnswer, recommendations, reference);
		if (updated > 0) {
			events.publishEvent(new ChatMessageFinished(id, ChatMessageStatus.COMPLETED, completedAnswer, null, recommendations));
		}
	}

	private <T> T timed(long messageId, String stage, Supplier<T> operation) {
		long start = System.nanoTime();
		try {
			return operation.get();
		} finally {
			long elapsed = System.nanoTime() - start;
			meters.timer("chat.worker.stage", "stage", stage).record(elapsed, TimeUnit.NANOSECONDS);
			log.debug("chat stage messageId={} stage={} elapsedMs={}", messageId, stage, TimeUnit.NANOSECONDS.toMillis(elapsed));
		}
	}

	private ChatAnswerService.Answer streamAnswer(long id, int attempt, ChatContext context, InterpretedQuestion question,
		StringBuilder answer, long startedNanos) {
		long interval = TimeUnit.MILLISECONDS.toNanos(100);
		var lastPublished = new AtomicLong();
		return answerService.streamResolved(context, question, chunk -> {
			if (!chunk.isEmpty()) {
				boolean first = answer.isEmpty();
				answer.append(chunk);
				long now = System.nanoTime();
				if (first || now - lastPublished.get() >= interval) {
					events.publishEvent(new ChatMessageProgress(id, attempt, answer.toString()));
					lastPublished.set(now);
				}
				if (first && attempt == 1) {
					firstChunk.record(System.nanoTime() - startedNanos, TimeUnit.NANOSECONDS);
				}
			}
		});
	}
}
