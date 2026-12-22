package com.njoytrip.application.chat;

import java.util.EnumSet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.chat.provider.ChatSender;
import com.njoytrip.application.chat.required.ChatMessageRepository;
import com.njoytrip.application.chat.required.ChatRoomRepository;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.TripErrorCode;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.ChatRoom;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;
import com.njoytrip.domain.trip.Trip;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class ChatModifyService implements ChatSender {

	private final ChatRoomRepository rooms;
	private final ChatMessageRepository messages;
	private final TripRepository trips;
	private final ApplicationEventPublisher events;

	@Value("${chat.enabled:false}")
	private boolean enabled;

	@Override
	public ChatMessage send(long memberId, long planId, String question) {
		Trip trip = trips.findLockedByIdAndMemberId(planId, memberId)
			.orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_NOT_FOUND));

		if (!enabled) {
			throw new BusinessException(ChatErrorCode.CHAT_UNAVAILABLE);
		}

		ChatRoom room = rooms.findByTrip_Id(planId)
			.orElseGet(() -> rooms.save(ChatRoom.create(trip)));
		if (messages.existsByRoom_IdAndStatusIn(room.getId(),
			EnumSet.of(ChatMessageStatus.PENDING, ChatMessageStatus.PROCESSING))) {
			throw new BusinessException(ChatErrorCode.MESSAGE_IN_PROGRESS);
		}
		ChatMessage message = messages.save(ChatMessage.create(room, question));
		events.publishEvent(new ChatMessageQueued(message.getId(), message.getRoomId()));
		return message;
	}
}
