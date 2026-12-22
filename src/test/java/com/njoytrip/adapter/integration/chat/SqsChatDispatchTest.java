package com.njoytrip.adapter.integration.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.application.chat.provider.ChatSender;
import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.trip.Trip;

@EnabledIfEnvironmentVariable(named = "CHAT_TEST_SQS_QUEUE_URL", matches = ".+")
@SpringBootTest(properties = {
	"spring.datasource.url=jdbc:h2:mem:chat-sqs;MODE=MySQL;DB_CLOSE_DELAY=-1",
	"chat.enabled=true",
	"chat.sqs.enabled=true",
	"chat.sqs.region=ap-northeast-2",
	"chat.sqs.endpoint=${CHAT_SQS_ENDPOINT:http://localhost:9324}",
	"chat.sqs.queue-url=${CHAT_TEST_SQS_QUEUE_URL}",
	"chat.poll-interval=1h",
	"chat.worker-concurrency=2"
})
@Import({NJoyTripTestConfiguration.class, SqsChatDispatchTest.BlockingBotConfig.class})
class SqsChatDispatchTest {

	@Autowired ChatSender chatSender;
	@Autowired ChatMessageWorkRepository messages;
	@Autowired MemberRepository members;
	@Autowired TripRepository trips;
	@Autowired BlockingBot bot;

	@Test
	void processesDifferentRoomsInParallel() throws InterruptedException {
		var identity = MemberFixture.createOAuthIdentity(UUID.randomUUID().toString());
		long memberId = members.save(MemberFixture.createMember(identity)).getId();
		long firstTrip = trips.save(Trip.create(memberId, "서울 여행", null, null)).getId();
		long secondTrip = trips.save(Trip.create(memberId, "속초 여행", null, null)).getId();

		long firstMessage = chatSender.send(memberId, firstTrip, "서울 질문").getId();
		long secondMessage = chatSender.send(memberId, secondTrip, "속초 질문").getId();

		try {
			assertThat(bot.started.await(10, TimeUnit.SECONDS)).isTrue();
			assertThatThrownBy(() -> chatSender.send(memberId, firstTrip, "같은 방의 다음 질문"))
				.isInstanceOf(BusinessException.class);
		} finally {
			bot.finish.countDown();
		}

		await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
			assertThat(messages.findById(firstMessage).orElseThrow().getStatus()).isEqualTo(ChatMessageStatus.COMPLETED);
			assertThat(messages.findById(secondMessage).orElseThrow().getStatus()).isEqualTo(ChatMessageStatus.COMPLETED);
		});
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class BlockingBotConfig {

		@Bean
		@Primary
		BlockingBot blockingBot() {
			return new BlockingBot();
		}
	}

	static class BlockingBot implements ChatBot {

		final CountDownLatch started = new CountDownLatch(2);
		final CountDownLatch finish = new CountDownLatch(1);

		@Override
		public void streamAnswer(String question, List<ChatMessage> history, Consumer<String> onChunk) {
			started.countDown();
			try {
				if (!finish.await(15, TimeUnit.SECONDS)) {
					throw new IllegalStateException("Both chat workers did not start");
				}
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException(exception);
			}
			onChunk.accept(question);
		}
	}
}
