package com.njoytrip.application.chat;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.njoytrip.application.chat.provider.ChatContextFinder;
import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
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

	private final ChatMessageWorkRepository work;
	private final ChatContextFinder contexts;
	private final ChatBot bot;
	private final ApplicationEventPublisher events;

	private final Optional<ChatTripProposal> proposals;
	private final ChatProposalCompletion proposalCompletion;

	@Scheduled(fixedDelayString = "${chat.poll-interval}", initialDelayString = "${chat.poll-interval}",
		scheduler = "chatScheduler")
	void processDueMessages() {
		work.failExpired(MAX_ATTEMPTS);
		for (long id : work.findDue(MAX_ATTEMPTS, PageRequest.of(0, BATCH_SIZE))) {
			int attempt = work.claim(id, LEASE_SECONDS, MAX_ATTEMPTS);
			if (attempt > 0) {
				process(id, attempt);
			}
		}
	}

	private void process(long id, int attempt) {
		var answer = new StringBuilder();
		try {
			var context = contexts.findContext(id);
			var proposal = proposals.flatMap(service -> service.propose(context)).orElse(null);
			if (proposal != null && proposal.draft() != null) {
				proposalCompletion.complete(context, attempt, proposal.draft()).ifPresent(events::publishEvent);
				return;
			}
			if (proposal == null) {
				streamAnswer(id, attempt, context, answer);
			} else {
				answer.append(proposal.message());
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
		if (work.complete(id, attempt, completedAnswer) > 0) {
			events.publishEvent(new ChatMessageFinished(id, ChatMessageStatus.COMPLETED, completedAnswer));
		}
	}
	private void streamAnswer(long id, int attempt, ChatContext context, StringBuilder answer) {
		bot.streamAnswer(context, chunk -> {
			if (!chunk.isEmpty()) {
				answer.append(chunk);
				events.publishEvent(new ChatMessageProgress(id, attempt, answer.toString()));
			}
		});
	}

}
