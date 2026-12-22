package com.njoytrip.adapter.integration.chat;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;

import com.njoytrip.application.chat.ChatMessageQueued;
import com.njoytrip.application.chat.ChatWorker;

import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.DeleteMessageResponse;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;

class SqsChatQueueTest {

	private static final String QUEUE_URL = "http://localhost/queue/chat.fifo";

	private final SqsAsyncClient sqs = mock(SqsAsyncClient.class);
	private final ChatWorker worker = mock(ChatWorker.class);
	private final SqsChatQueue queue = new SqsChatQueue(sqs, worker, QUEUE_URL);

	@Test
	void groupsMessagesByRoom() {
		given(sqs.sendMessage(ArgumentMatchers.<Consumer<SendMessageRequest.Builder>>any()))
			.willAnswer(invocation -> {
				var builder = SendMessageRequest.builder();
				invocation.<Consumer<SendMessageRequest.Builder>>getArgument(0).accept(builder);
				assertThat(builder.build().messageGroupId()).isEqualTo("7");
				assertThat(builder.build().messageDeduplicationId()).isEqualTo("12");
				assertThat(builder.build().messageBody()).isEqualTo("12");
				return completedFuture(SendMessageResponse.builder().build());
			});

		queue.publish(new ChatMessageQueued(12, 7));

		then(sqs).should().sendMessage(ArgumentMatchers.<Consumer<SendMessageRequest.Builder>>any());
	}

	@Test
	void acknowledgesAfterWorkerCallback() {
		given(worker.availableSlots()).willReturn(1);
		given(sqs.receiveMessage(ArgumentMatchers.<Consumer<ReceiveMessageRequest.Builder>>any()))
			.willReturn(completedFuture(ReceiveMessageResponse.builder().messages(
				Message.builder().body("12").receiptHandle("receipt").build(),
				Message.builder().body("invalid").build()).build()));
		given(sqs.deleteMessage(ArgumentMatchers.<Consumer<DeleteMessageRequest.Builder>>any()))
			.willReturn(completedFuture(DeleteMessageResponse.builder().build()));

		queue.receive();

		var acknowledge = ArgumentCaptor.forClass(Runnable.class);
		then(worker).should().submitQueued(eq(12L), acknowledge.capture());
		then(sqs).should(never()).deleteMessage(ArgumentMatchers.<Consumer<DeleteMessageRequest.Builder>>any());

		acknowledge.getValue().run();

		then(sqs).should().deleteMessage(ArgumentMatchers.<Consumer<DeleteMessageRequest.Builder>>any());
	}

	@Test
	void skipsReceiveWhenWorkersAreBusy() {
		queue.receive();

		then(sqs).shouldHaveNoInteractions();
	}

	@Test
	void requiresFifoQueue() {
		assertThatIllegalArgumentException().isThrownBy(() -> new SqsChatQueue(sqs, worker, "http://localhost/standard"));
	}
}
