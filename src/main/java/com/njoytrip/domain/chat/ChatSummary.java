package com.njoytrip.domain.chat;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "chat_summary")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatSummary {

	public static final int MAX_LENGTH = 5_000;

	@Id
	private Long roomId;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String summary;

	@Column(nullable = false)
	private long lastSummarizedMessageId;

	@Column(nullable = false)
	private LocalDateTime updatedAt;

	public ChatSummary(long roomId) {
		this.roomId = roomId;
	}

	public void update(String summary, long lastMessageId) {
		this.summary = summary;
		this.lastSummarizedMessageId = lastMessageId;
		this.updatedAt = LocalDateTime.now();
	}
}
