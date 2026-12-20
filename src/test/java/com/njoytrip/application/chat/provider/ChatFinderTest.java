package com.njoytrip.application.chat.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.chat.ChatErrorCode;
import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.application.chat.required.ChatMessageRepository;
import com.njoytrip.application.chat.required.ChatRoomRepository;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.ChatRoom;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.trip.Trip;

@SpringBootTest
@Transactional
@Import(NJoyTripTestConfiguration.class)
class ChatFinderTest {

	@Autowired ChatFinder chatFinder;
	@Autowired MemberRepository memberRepository;
	@Autowired TripRepository tripRepository;
	@Autowired ChatRoomRepository chatRoomRepository;
	@Autowired ChatMessageRepository chatMessageRepository;

	private long memberId;
	private Trip trip;

	@BeforeEach
	void setUp() {
		var identity = MemberFixture.createOAuthIdentity(UUID.randomUUID().toString());
		memberId = memberRepository.save(MemberFixture.createMember(identity)).getId();
		trip = tripRepository.save(Trip.create(memberId, "제주 여행", null, null));
	}

	@Test
	void findsMessagesFromCursor() {
		var room = chatRoomRepository.save(ChatRoom.create(trip));
		var first = chatMessageRepository.save(ChatMessage.create(room, "첫 질문"));
		var second = chatMessageRepository.save(ChatMessage.create(room, "두 번째 질문"));

		var firstPage = chatFinder.findMessages(memberId, trip.getId(), Long.MAX_VALUE, 1);
		assertThat(firstPage.content()).extracting(ChatMessage::getId).containsExactly(second.getId());
		assertThat(firstPage.hasNext()).isTrue();
		assertThat(firstPage.nextCursor()).isEqualTo(second.getId());

		var lastPage = chatFinder.findMessages(memberId, trip.getId(), firstPage.nextCursor(), 1);
		assertThat(lastPage.content()).extracting(ChatMessage::getId).containsExactly(first.getId());
		assertThat(lastPage.hasNext()).isFalse();
		assertThat(lastPage.nextCursor()).isNull();
	}

	@Test
	void findsMessageWithinItsTrip() {
		var room = chatRoomRepository.save(ChatRoom.create(trip));
		var message = chatMessageRepository.save(ChatMessage.create(room, "제주 여행지를 추천해 줘."));
		var otherTrip = tripRepository.save(Trip.create(memberId, "부산 여행", null, null));

		assertThat(chatFinder.findMessage(memberId, trip.getId(), message.getId()).getQuestion())
			.isEqualTo("제주 여행지를 추천해 줘.");
		assertThatThrownBy(() -> chatFinder.findMessage(memberId, otherTrip.getId(), message.getId()))
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(ChatErrorCode.MESSAGE_NOT_FOUND));
	}
}
