package com.njoytrip.domain.chat;

import static java.util.Objects.requireNonNull;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.hibernate.annotations.CurrentTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

import com.njoytrip.domain.AbstractEntity;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;
import com.njoytrip.domain.trip.TripProposal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "chat_message")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessage extends AbstractEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "room_id", nullable = false, updatable = false)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private ChatRoom room;

	@Column(nullable = false, length = 2000)
	private String question;

	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "proposal_id")
	private TripProposal proposal;

	@Column(columnDefinition = "TEXT")
	private String answer;

	@Column(nullable = false)
	private boolean memoAnswer;

	@Column(columnDefinition = "TEXT")
	private String itineraryContext;

	@JdbcTypeCode(SqlTypes.JSON)
	private List<ChatRecommendation> recommendations;

	@JdbcTypeCode(SqlTypes.JSON)
	private ChatReplyReference replyReference;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, length = 20)
	private ChatMessageStatus status;

	@Column(nullable = false)
	private int attemptCount;

	@CurrentTimestamp(event = EventType.INSERT)
	@Column(nullable = false)
	private LocalDateTime nextDispatchAt;

	private LocalDateTime processingUntil;

	@Column(nullable = false, updatable = false)
	private LocalDateTime createdAt;

	public static ChatMessage create(ChatRoom room, String question) {
		ChatMessage message = new ChatMessage();
		message.room = requireNonNull(room);
		message.question = requireNonNull(question).strip();
		message.status = ChatMessageStatus.PENDING;
		message.createdAt = LocalDateTime.now();
		return message;
	}

	public String getAnswerForContext() {
		if (itineraryContext != null) {
			return itineraryContext;
		}
		if (memoAnswer) {
			return "저장된 방문 메모를 확인했어요.";
		}
		if (recommendations == null || recommendations.isEmpty()) {
			return answer;
		}
		var names = recommendations.stream().map(ChatRecommendation::name).distinct().collect(Collectors.joining(", "));
		return answer + "\n추천 장소: " + names;
	}

	public List<ChatRecommendation> getRecommendations() {
		return recommendations == null ? List.of() : List.copyOf(recommendations);
	}

	public Long getProposalId() {
		return proposal == null ? null : proposal.getId();
	}

	public long getRoomId() {
		return room.getId();
	}
}
