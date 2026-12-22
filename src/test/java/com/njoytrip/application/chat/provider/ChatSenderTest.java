package com.njoytrip.application.chat.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.chat.ChatErrorCode;
import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.application.chat.required.ChatQuestionInterpreter;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.trip.Trip;

@SpringBootTest(properties = "chat.enabled=true")
@Transactional
@Import(NJoyTripTestConfiguration.class)
class ChatSenderTest {

	@MockitoBean ChatBot bot;
	@MockitoBean ChatQuestionInterpreter interpreter;

	@Autowired ChatSender chatSender;
	@Autowired ChatFinder chatFinder;
	@Autowired MemberRepository memberRepository;
	@Autowired TripRepository tripRepository;

	private long memberId;
	private long planId;

	@BeforeEach
	void setUp() {
		var identity = MemberFixture.createOAuthIdentity(UUID.randomUUID().toString());
		memberId = memberRepository.save(MemberFixture.createMember(identity)).getId();
		planId = tripRepository.save(Trip.create(memberId, "제주 여행", null, null)).getId();
	}

	@Test
	void sendsPendingMessage() {
		ChatMessage message = chatSender.send(memberId, planId, "제주 여행지를 추천해 줘.");

		assertThat(chatFinder.findMessage(memberId, planId, message.getId()).getStatus())
			.isEqualTo(ChatMessageStatus.PENDING);
	}

	@Test
	void rejectsAnotherMessageWhilePending() {
		chatSender.send(memberId, planId, "제주 여행지를 추천해 줘.");

		assertThatThrownBy(() -> chatSender.send(memberId, planId, "비가 오면 어디 갈까?"))
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(ChatErrorCode.MESSAGE_IN_PROGRESS));
	}
}
