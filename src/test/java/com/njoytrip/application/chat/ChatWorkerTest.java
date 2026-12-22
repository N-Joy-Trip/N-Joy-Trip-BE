package com.njoytrip.application.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.adapter.integration.chat.MockTravelChatBot;
import com.njoytrip.application.chat.provider.ChatContextFinder;
import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.application.chat.required.ChatMessageRepository;
import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.application.chat.required.ChatRoomRepository;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.ChatRoom;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.trip.Trip;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:chat-worker;MODE=MySQL;DB_CLOSE_DELAY=-1")
@Import(NJoyTripTestConfiguration.class)
class ChatWorkerTest {

	private static final String QUESTION = "서울 여행지를 추천해 줘";

	@Autowired ChatMessageWorkRepository work;
	@Autowired ChatContextFinder contexts;
	@Autowired ChatMessageRepository messages;
	@Autowired ChatRoomRepository rooms;
	@Autowired MemberRepository members;
	@Autowired TripRepository trips;
	@Autowired JdbcClient jdbc;
	@Autowired ApplicationEventPublisher events;

	private final TaskExecutor dispatcher = mock(TaskExecutor.class);
	private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

	private long messageId;
	private ChatRoom room;

	@BeforeEach
	void createMessage() {
		var identity = MemberFixture.createOAuthIdentity(UUID.randomUUID().toString());
		var member = members.save(MemberFixture.createMember(identity));
		var trip = trips.save(Trip.create(member.getId(), "서울 여행", null, null));
		room = rooms.save(ChatRoom.create(trip));
		messageId = messages.save(ChatMessage.create(room, QUESTION)).getId();
	}

	@Test
	void savesMockAnswerOnce() {
		var worker = new ChatWorker(work, contexts, new MockTravelChatBot(Duration.ZERO), events, Optional.empty(), null,
			new SyncTaskExecutor(), dispatcher, meterRegistry, 1);

		worker.processDueMessages();
		worker.processDueMessages();

		var message = message();
		assertThat(message.getStatus()).isEqualTo(ChatMessageStatus.COMPLETED);
		assertThat(message.getAnswer()).isEqualTo("가까운 관광지끼리 묶고, 운영시간과 이동 시간을 확인해 일정을 짜 보세요.");
		assertThat(message.getAttemptCount()).isEqualTo(1);
		assertThat(meterRegistry.get("chat.worker.queue.wait").timer().count()).isEqualTo(1);
		assertThat(meterRegistry.get("chat.worker.first.chunk").timer().count()).isEqualTo(1);
	}

	@Test
	void retriesDueMessagesAndStopsAfterThirdFailure() {
		ChatBot bot = mock(ChatBot.class);
		willThrow(new IllegalStateException("answer generation failed"))
			.given(bot).streamAnswer(any(), any());
		var worker = new ChatWorker(work, contexts, bot, events, Optional.empty(), null, new SyncTaskExecutor(), dispatcher, meterRegistry, 1);

		var firstAttemptStartedAt = LocalDateTime.now();
		worker.processDueMessages();
		assertRetryScheduled(1, firstAttemptStartedAt.plusSeconds(1));

		jdbc.sql("UPDATE chat_message SET next_dispatch_at=TIMESTAMPADD(SECOND, 60, CURRENT_TIMESTAMP) WHERE id=?")
			.param(messageId).update();
		assertThat(work.claim(messageId, 120, 3)).isZero();

		makeDue();
		var secondAttemptStartedAt = LocalDateTime.now();
		worker.processDueMessages();
		assertRetryScheduled(2, secondAttemptStartedAt.plusSeconds(2));

		makeDue();
		worker.processDueMessages();
		worker.processDueMessages();

		assertThat(message().getStatus()).isEqualTo(ChatMessageStatus.FAILED);
		assertThat(message().getAttemptCount()).isEqualTo(3);
		then(bot).should(times(3)).streamAnswer(argThat(context ->
			context.messageId() == messageId && QUESTION.equals(context.question()) && context.history().isEmpty()
				&& context.trip().title().equals("서울 여행")), any());
		assertThat(meterRegistry.get("chat.worker.queue.wait").timer().count()).isEqualTo(1);
	}

	@Test
	void onlyOneWorkerCanClaimTheSameMessage() throws Exception {
		Callable<Integer> claim = () -> work.claim(messageId, 120, 3);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var claims = executor.invokeAll(List.of(claim, claim));
			assertThat(List.of(claims.get(0).get(), claims.get(1).get())).containsExactlyInAnyOrder(1, 0);
		}
		assertThat(message().getAttemptCount()).isEqualTo(1);
	}

	@Test
	void rejectsCompletionFromExpiredAttempt() {
		int firstAttempt = work.claim(messageId, 120, 3);
		assertThat(work.claim(messageId, 120, 3)).isZero();

		expireLease();
		int secondAttempt = work.claim(messageId, 120, 3);

		assertThat(secondAttempt).isEqualTo(firstAttempt + 1);
		assertThat(work.complete(messageId, firstAttempt, "이전 답변")).isZero();
		assertThat(work.complete(messageId, secondAttempt, "새 답변")).isEqualTo(1);
		assertThat(message().getAnswer()).isEqualTo("새 답변");
	}

	@Test
	void marksExpiredFinalAttemptAsFailed() {
		work.claim(messageId, 120, 3);
		expireLease();
		work.claim(messageId, 120, 3);
		expireLease();
		assertThat(work.claim(messageId, 120, 3)).isEqualTo(3);
		expireLease();

		new ChatWorker(work, contexts, new MockTravelChatBot(Duration.ZERO), events, Optional.empty(), null,
			new SyncTaskExecutor(), dispatcher, meterRegistry, 1).processDueMessages();

		assertThat(message().getStatus()).isEqualTo(ChatMessageStatus.FAILED);
		assertThat(message().getAnswer()).isNull();
	}


	@Test
	void completedMessageCannotBeFailedByExpirySweep() {
		work.claim(messageId, 120, 3);
		expireLease();
		work.claim(messageId, 120, 3);
		expireLease();
		int attempt = work.claim(messageId, 120, 3);
		expireLease();

		assertThat(work.findExpiredIds(3, PageRequest.of(0, 10))).contains(messageId);
		assertThat(work.complete(messageId, attempt, "완료된 답변")).isEqualTo(1);

		assertThat(work.failExpired(messageId, 3)).isZero();
		assertThat(message().getStatus()).isEqualTo(ChatMessageStatus.COMPLETED);
		assertThat(message().getAnswer()).isEqualTo("완료된 답변");
	}

	@Test
	void waitsForPreviousQuestionWhileOtherRoomsCanRun() throws Exception {
		long nextInRoom = messages.save(ChatMessage.create(room, "두 번째 질문")).getId();
		var otherTrip = trips.save(Trip.create(room.getMemberId(), "별도 여행", null, null));
		var otherRoom = rooms.save(ChatRoom.create(otherTrip));
		long otherId = messages.save(ChatMessage.create(otherRoom, "다른 방 질문")).getId();
		jdbc.sql("UPDATE chat_message SET next_dispatch_at=TIMESTAMPADD(SECOND, 60, CURRENT_TIMESTAMP) WHERE id=?")
			.param(messageId).update();
		assertThat(work.findDue(3, PageRequest.of(0, 10))).contains(otherId).doesNotContain(nextInRoom);
		makeDue();

		var started = new CountDownLatch(2);
		var finish = new CountDownLatch(1);
		ChatBot bot = (context, onChunk) -> {
			started.countDown();
			try {
				if (!finish.await(5, TimeUnit.SECONDS)) {
					throw new IllegalStateException("Parallel chat tasks did not arrive");
				}
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException(exception);
			}
			onChunk.accept(context.question());
		};

		try (var executor = Executors.newFixedThreadPool(2)) {
			var worker = new ChatWorker(work, contexts, bot, events, Optional.empty(), null, executor::execute, dispatcher, meterRegistry, 2);
			worker.processDueMessages();
			try {
				assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
				assertThat(work.findById(nextInRoom).orElseThrow().getStatus()).isEqualTo(ChatMessageStatus.PENDING);
			} finally {
				finish.countDown();
			}
		}

		assertThat(work.findDue(3, PageRequest.of(0, 10))).contains(nextInRoom);
		assertThat(message().getStatus()).isEqualTo(ChatMessageStatus.COMPLETED);
		assertThat(work.findById(otherId).orElseThrow().getStatus()).isEqualTo(ChatMessageStatus.COMPLETED);

		var nextWorker = new ChatWorker(work, contexts, (context, onChunk) -> onChunk.accept(context.question()),
			events, Optional.empty(), null, new SyncTaskExecutor(), dispatcher, meterRegistry, 1);
		nextWorker.processDueMessages();
		assertThat(work.findById(nextInRoom).orElseThrow().getStatus()).isEqualTo(ChatMessageStatus.COMPLETED);
	}


	@Test
	void dispatchesNextMessageWhenAnswerEnds() {
		long nextId = messages.save(ChatMessage.create(room, "다음 질문")).getId();
		var refills = new ArrayDeque<Runnable>();
		ChatBot bot = (context, onChunk) -> onChunk.accept(context.question());
		var worker = new ChatWorker(work, contexts, bot, events, Optional.empty(), null, new SyncTaskExecutor(), refills::add, meterRegistry, 1);

		worker.processDueMessages();

		assertThat(message().getStatus()).isEqualTo(ChatMessageStatus.COMPLETED);
		assertThat(work.findById(nextId).orElseThrow().getStatus()).isEqualTo(ChatMessageStatus.PENDING);
		assertThat(refills).hasSize(1);

		refills.remove().run();

		assertThat(work.findById(nextId).orElseThrow().getStatus()).isEqualTo(ChatMessageStatus.COMPLETED);
	}

	private ChatMessage message() {
		return work.findById(messageId).orElseThrow();
	}

	private void assertRetryScheduled(int attempt, LocalDateTime earliestRetry) {
		var message = message();
		assertThat(message.getStatus()).isEqualTo(ChatMessageStatus.PENDING);
		assertThat(message.getAttemptCount()).isEqualTo(attempt);
		assertThat(message.getProcessingUntil()).isNull();
		assertThat(message.getNextDispatchAt()).isAfterOrEqualTo(earliestRetry);
	}

	private void makeDue() {
		jdbc.sql("UPDATE chat_message SET next_dispatch_at=CURRENT_TIMESTAMP WHERE id=?")
			.param(messageId).update();
	}

	private void expireLease() {
		jdbc.sql("UPDATE chat_message SET processing_until=CURRENT_TIMESTAMP WHERE id=?")
			.param(messageId).update();
	}
}
