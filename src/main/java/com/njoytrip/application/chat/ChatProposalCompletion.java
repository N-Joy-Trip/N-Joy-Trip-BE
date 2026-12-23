package com.njoytrip.application.chat;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.application.trip.required.TripProposalRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;
import com.njoytrip.domain.trip.TripProposal;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class ChatProposalCompletion {

	private final TripRepository trips;
	private final TripProposalRepository proposals;
	private final ChatMessageWorkRepository messages;
	private final EntityManager entityManager;

	@Transactional
	Optional<ChatMessageFinished> complete(ChatContext context, int attempt, ChatTripProposal.Draft draft, String proposalMessage) {
		long messageId = context.messageId();
		long tripId = context.trip().planId();
		var trip = messages.findRoomOwner(messageId, tripId)
			.flatMap(owner -> trips.findLockedByIdAndMemberId(tripId, owner)).orElse(null);
		if (trip == null) {
			return Optional.empty();
		}
		if (trip.getRevision() != context.trip().revision()) {
			String answer = "제안 생성 중 여행 일정이 바뀌었어요. 다시 요청해 주세요.";
			if (messages.complete(messageId, attempt, answer) == 0) {
				return Optional.empty();
			}
			return Optional.of(new ChatMessageFinished(messageId, ChatMessageStatus.COMPLETED, answer));
		}
		String answer = proposalMessage == null
			? "여행 일정 제안을 만들었어요. 미리보기에서 기존 일정과 비교해 보세요."
			: proposalMessage + " 미리보기에서 기존 일정과 비교해 보세요.";
		if (!draft.operatingWarnings().isEmpty()) {
			answer += "\n" + String.join(" ", draft.operatingWarnings());
		}
		var proposal = proposals.saveAndFlush(TripProposal.create(trip, draft.before(), draft.after(), draft.removedPlaceIds(),
			id -> entityManager.getReference(Attraction.class, id)));
		if (messages.completeWithProposal(messageId, attempt, answer, proposal) == 0) {
			TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
			return Optional.empty();
		}
		return Optional.of(new ChatMessageFinished(messageId, ChatMessageStatus.COMPLETED, answer, proposal.getId()));
	}
}
