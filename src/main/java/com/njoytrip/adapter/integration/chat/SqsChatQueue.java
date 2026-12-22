package com.njoytrip.adapter.integration.chat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.njoytrip.application.chat.ChatMessageQueued;
import com.njoytrip.application.chat.ChatWorker;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.Message;

@Slf4j
@Component
@ConditionalOnProperty(name = {"chat.enabled", "chat.sqs.enabled"}, havingValue = "true")
public class SqsChatQueue {

	private static final int RECEIVE_BATCH_LIMIT = 10;
	private static final int LONG_POLL_SECONDS = 10;

	private final SqsAsyncClient sqs;
	private final ChatWorker worker;
	private final String queueUrl;

	public SqsChatQueue(SqsAsyncClient sqs, ChatWorker worker, @Value("${chat.sqs.queue-url}") String queueUrl) {
		if (!queueUrl.endsWith(".fifo")) {
			throw new IllegalArgumentException("A FIFO queue URL is required for chat");
		}
		this.sqs = sqs;
		this.worker = worker;
		this.queueUrl = queueUrl;
	}

	@TransactionalEventListener
	void publish(ChatMessageQueued event) {
		try {
			sqs.sendMessage(request -> request.queueUrl(queueUrl)
				.messageBody(Long.toString(event.messageId()))
				.messageGroupId(Long.toString(event.roomId()))
				.messageDeduplicationId(Long.toString(event.messageId())))
				.whenComplete((response, error) -> {
					if (error != null) {
						log.warn("Chat queue publish failed: messageId={}", event.messageId(), error);
					}
				});
		} catch (RuntimeException exception) {
			log.warn("Chat queue publish failed: messageId={}", event.messageId(), exception);
		}
	}

	@Scheduled(fixedDelay = 100, scheduler = "chatSqsScheduler")
	void receive() {
		int slots = worker.availableSlots();
		if (slots == 0) {
			return;
		}
		var response = sqs.receiveMessage(request -> request.queueUrl(queueUrl)
			.waitTimeSeconds(LONG_POLL_SECONDS).maxNumberOfMessages(Math.min(slots, RECEIVE_BATCH_LIMIT))).join();
		response.messages().forEach(this::dispatch);
	}

	private void dispatch(Message message) {
		long id;
		try {
			id = Long.parseLong(message.body());
		} catch (NumberFormatException exception) {
			log.warn("Chat queue returned an invalid message ID: sqsMessageId={}", message.messageId());
			return;
		}
		worker.submitQueued(id, () -> acknowledge(message));
	}

	private void acknowledge(Message message) {
		try {
			sqs.deleteMessage(request -> request.queueUrl(queueUrl).receiptHandle(message.receiptHandle()))
				.whenComplete((response, error) -> {
					if (error != null) {
						log.warn("Chat queue acknowledgement failed: sqsMessageId={}", message.messageId(), error);
					}
				});
		} catch (RuntimeException exception) {
			log.warn("Chat queue acknowledgement failed: sqsMessageId={}", message.messageId(), exception);
		}
	}
}
