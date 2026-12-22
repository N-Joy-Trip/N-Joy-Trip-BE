package com.njoytrip.application.chat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.chat.provider.ChatContextFinder;
import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.application.chat.required.ChatSummaryRepository;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.domain.chat.ChatSummary;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ChatContextService implements ChatContextFinder {

	private final ChatMessageWorkRepository work;
	private final ChatSummaryRepository summaries;

	@Value("${chat.summary.enabled:false}")
	private boolean summaryEnabled;

	@Override
	public ChatContext findContext(long messageId) {
		var message = work.findWithOwnedTrip(messageId)
			.orElseThrow(() -> new BusinessException(ChatErrorCode.MESSAGE_NOT_FOUND));
		var trip = message.getRoom().getTrip();
		long roomId = message.getRoomId();
		var summary = summaries.findById(roomId).filter(value -> value.getLastSummarizedMessageId() < messageId);
		var history = (summaryEnabled || summary.isPresent()
			? work.findCompletedAfter(roomId, summary.map(ChatSummary::getLastSummarizedMessageId).orElse(0L),
				messageId - 1, Pageable.unpaged())
			: work.findRecentCompleted(roomId, messageId, PageRequest.of(0, ChatSummaryService.RECENT_TURNS)).reversed())
			.stream()
			.map(m -> new ChatContext.ConversationTurn(m.getQuestion(), m.getAnswer()))
			.toList();
		var schedule = new TripContext(trip.getId(), trip.getTitle(), trip.getStartDate(), trip.getEndDate(),
			work.findVisits(trip.getId()), trip.getRevision());
		return new ChatContext(messageId, roomId, message.getQuestion(), history,
			summary.map(ChatSummary::getSummary).orElse(null), schedule);
	}
}
