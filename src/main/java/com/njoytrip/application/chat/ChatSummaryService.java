package com.njoytrip.application.chat;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.njoytrip.application.chat.ChatContext.ConversationTurn;
import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.application.chat.required.ChatSummarizer;
import com.njoytrip.application.chat.required.ChatSummaryRepository;
import com.njoytrip.domain.chat.ChatSummary;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@ConditionalOnProperty(name = "chat.summary.enabled", havingValue = "true")
public class ChatSummaryService {

	static final int RECENT_TURNS = 10;
	private static final int SUMMARY_BATCH_SIZE = 5;

	private final ChatMessageWorkRepository work;
	private final ChatSummaryRepository summaries;
	private final ChatSummarizer summarizer;
	private final PlatformTransactionManager transactionManager;

	private final TaskExecutor executor;

	public ChatSummaryService(ChatMessageWorkRepository work, ChatSummaryRepository summaries, ChatSummarizer summarizer,
		PlatformTransactionManager transactionManager, @Qualifier("chatSummaryExecutor") TaskExecutor executor) {
		this.work = work;
		this.summaries = summaries;
		this.summarizer = summarizer;
		this.transactionManager = transactionManager;
		this.executor = executor;
	}

	@EventListener
	@Order(1)
	void schedule(ChatMessageFinished event) {
		if (event.status() == ChatMessageStatus.COMPLETED) {
			try {
				executor.execute(() -> onFinished(event));
			} catch (TaskRejectedException rejected) {
				log.debug("Chat summary queue is full: messageId={}", event.messageId());
			}
		}
	}

	void onFinished(ChatMessageFinished event) {
		if (event.status() != ChatMessageStatus.COMPLETED) {
			return;
		}
		try {
			refresh(event.messageId());
		} catch (RuntimeException exception) {
			log.warn("Chat summary refresh failed: messageId={}, error={}",
				event.messageId(), exception.getClass().getSimpleName());
		}
	}

	private void refresh(long messageId) {
		var message = work.findWithOwnedTrip(messageId).orElse(null);
		if (message == null || message.getStatus() != ChatMessageStatus.COMPLETED) {
			return;
		}
		long roomId = message.getRoomId();
		var previous = summaries.findById(roomId);
		long checkpoint = previous.map(ChatSummary::getLastSummarizedMessageId).orElse(0L);
		int requiredTurns = SUMMARY_BATCH_SIZE + RECENT_TURNS;
		var completed = work.findCompletedAfter(roomId, checkpoint, messageId, PageRequest.of(0, requiredTurns));
		if (completed.size() < requiredTurns) {
			return;
		}
		var batch = completed.subList(0, SUMMARY_BATCH_SIZE);
		long nextCheckpoint = batch.getLast().getId();
		if (work.existsUnfinishedBefore(roomId, nextCheckpoint)) {
			return;
		}
		var turns = batch.stream().map(m -> new ConversationTurn(m.getQuestion(), m.getAnswerForContext())).toList();
		String summary = summarizer.summarize(previous.map(ChatSummary::getSummary).orElse(null), turns);
		if (summary == null || summary.isBlank() || summary.codePointCount(0, summary.length()) > ChatSummary.MAX_LENGTH) {
			throw new IllegalStateException("Invalid chat summary");
		}
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			if (summaries.lockRoom(roomId).isEmpty()) {
				return;
			}
			var current = summaries.findById(roomId).orElseGet(() -> new ChatSummary(roomId));
			if (current.getLastSummarizedMessageId() == checkpoint) {
				current.update(summary.strip(), nextCheckpoint);
				summaries.save(current);
			}
		});
	}
}
