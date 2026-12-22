package com.njoytrip.application.chat;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.chat.provider.ChatContextFinder;
import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.application.common.BusinessException;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ChatContextService implements ChatContextFinder {

	private static final int HISTORY_SIZE = 5;

	private final ChatMessageWorkRepository work;

	@Override
	public ChatContext findContext(long messageId) {
		var message = work.findWithOwnedTrip(messageId)
			.orElseThrow(() -> new BusinessException(ChatErrorCode.MESSAGE_NOT_FOUND));
		var trip = message.getRoom().getTrip();
		var history = work.findRecentCompleted(message.getRoomId(), messageId, PageRequest.of(0, HISTORY_SIZE))
			.reversed().stream()
			.map(m -> new ChatContext.ConversationTurn(m.getQuestion(), m.getAnswer()))
			.toList();
		var schedule = new TripContext(trip.getId(), trip.getTitle(), trip.getStartDate(), trip.getEndDate(),
			work.findVisits(trip.getId()));
		return new ChatContext(messageId, message.getRoomId(), message.getQuestion(), history, null, schedule);
	}
}
