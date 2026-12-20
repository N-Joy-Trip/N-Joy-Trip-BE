package com.njoytrip.domain.chat;

import static java.util.Objects.requireNonNull;

import java.time.LocalDateTime;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.njoytrip.domain.AbstractEntity;
import com.njoytrip.domain.trip.Trip;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "chat_room", uniqueConstraints = @UniqueConstraint(name = "uk_chat_room_trip", columnNames = "trip_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatRoom extends AbstractEntity {

	@Column(nullable = false)
	private long memberId;

	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "trip_id", updatable = false)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private Trip trip;

	@Column(nullable = false, length = 100)
	private String title;

	@Column(nullable = false, updatable = false)
	private LocalDateTime createdAt;

	public static ChatRoom create(Trip trip) {
		ChatRoom room = new ChatRoom();
		room.trip = requireNonNull(trip);
		room.memberId = trip.getMemberId();
		room.title = trip.getTitle();
		room.createdAt = LocalDateTime.now();
		return room;
	}
}
