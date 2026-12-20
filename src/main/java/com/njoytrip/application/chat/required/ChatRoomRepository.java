package com.njoytrip.application.chat.required;

import java.util.Optional;

import org.springframework.data.repository.Repository;

import com.njoytrip.domain.chat.ChatRoom;

public interface ChatRoomRepository extends Repository<ChatRoom, Long> {

	ChatRoom save(ChatRoom room);

	Optional<ChatRoom> findByTrip_Id(long tripId);
}
