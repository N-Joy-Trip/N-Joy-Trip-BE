package com.njoytrip.application.chat;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.chat.provider.ChatFinder;
import com.njoytrip.application.chat.required.ChatMessageRepository;
import com.njoytrip.application.chat.required.ChatRoomRepository;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.TripErrorCode;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.chat.ChatMessage;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ChatQueryService implements ChatFinder {

	private final ChatRoomRepository rooms;
	private final ChatMessageRepository messages;
	private final TripRepository trips;

	@Override
	public ChatMessageSlice findMessages(long memberId, long planId, long before, int size) {
		requireOwnedPlan(memberId, planId);
		List<ChatMessage> results = rooms.findByTrip_Id(planId)
			.map(room -> messages.findByRoom_IdAndIdLessThanOrderByIdDesc(room.getId(), before, PageRequest.of(0, size + 1)))
			.orElseGet(List::of);
		boolean hasNext = results.size() > size;
		List<ChatMessage> content = results.subList(0, Math.min(size, results.size()));
		Long nextCursor = hasNext ? content.getLast().getId() : null;
		return new ChatMessageSlice(content, nextCursor, hasNext);
	}

	@Override
	public ChatMessage findMessage(long memberId, long planId, long messageId) {
		requireOwnedPlan(memberId, planId);
		return rooms.findByTrip_Id(planId).flatMap(room -> messages.findByIdAndRoom_Id(messageId, room.getId()))
			.orElseThrow(() -> new BusinessException(ChatErrorCode.MESSAGE_NOT_FOUND));
	}

	private void requireOwnedPlan(long memberId, long planId) {
		trips.findByIdAndMemberId(planId, memberId)
			.orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_NOT_FOUND));
	}
}
