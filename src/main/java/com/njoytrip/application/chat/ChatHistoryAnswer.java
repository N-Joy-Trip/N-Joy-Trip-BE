package com.njoytrip.application.chat;

import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.application.trip.TripChangeHistory;
import com.njoytrip.application.trip.TripChangeHistory.AppliedChange;
import com.njoytrip.application.trip.TripChangeHistory.VisitChange;
import com.njoytrip.domain.chat.ChatReplyReference.Scope;
import com.njoytrip.domain.trip.TripProposalPlace.Visit;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class ChatHistoryAnswer {

	private static final DateTimeFormatter APPLIED_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	private final ChatMessageWorkRepository messages;
	private final TripChangeHistory history;

	String answer(ChatContext context, InterpretedQuestion question) {
		long tripId = context.trip().planId();
		var owner = messages.findRoomOwner(context.messageId(), tripId);
		if (owner.isEmpty()) {
			return "현재 여행의 변경 이력을 확인하지 못했어요.";
		}
		String name = question.searchQuery();
		var previous = ChatFollowUp.reference(context);
		boolean relative = ChatFollowUp.isPointer(name);
		Long visitId = relative && previous.scope() == Scope.VISIT && previous.places().size() == 1
			? previous.places().getFirst().visitId() : null;
		if (relative && visitId == null) {
			return "어느 방문의 변경 이력을 확인할까요?";
		}
		String reference = relative ? null : name;
		var changes = history.find(tripId, owner.orElseThrow());
		return changes.stream()
			.map(change -> new AppliedChange(change.appliedAt(), change.visits().stream()
				.filter(item -> matches(item, reference, visitId)).toList()))
			.filter(change -> !change.visits().isEmpty())
			.findFirst()
			.map(this::format)
			.orElse("승인된 챗봇 제안에서 해당 변경 이력을 찾지 못했어요.");
	}

	private static boolean matches(VisitChange change, String name, Long visitId) {
		if (name == null || name.isBlank()) {
			return visitId == null || Objects.equals(visitId, change.visit().sourcePlaceId());
		}
		return TripVisitResolver.normalizedName(change.visit().name()).contains(TripVisitResolver.normalizedName(name));
	}

	private String format(AppliedChange change) {
		String heading = change.appliedAt() == null ? "최근 반영한 일정 변경"
			: "최근 반영한 일정 변경 (" + APPLIED_TIME.format(change.appliedAt()) + ")";
		return heading + "\n" + change.visits().stream().limit(10).map(ChatHistoryAnswer::formatVisit).collect(Collectors.joining("\n"));
	}

	private static String formatVisit(VisitChange change) {
		var before = change.before();
		var after = change.after();
		if (before == null) {
			return "- " + after.name() + " 추가 · " + position(after);
		}
		if (after == null) {
			return "- " + before.name() + " 삭제 · 기존 " + position(before);
		}
		String action = Objects.equals(before.visitDate(), after.visitDate()) ? " 순서 변경 · " : " 이동 · ";
		return "- " + before.name() + action + position(before) + " → " + position(after);
	}

	private static String position(Visit visit) {
		return (visit.visitDate() == null ? "날짜 미지정" : visit.visitDate().toString()) + " " + visit.visitOrder() + "번째";
	}
}
