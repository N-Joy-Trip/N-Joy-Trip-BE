package com.njoytrip.application.chat.required;

import java.util.Optional;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import com.njoytrip.domain.chat.ChatSummary;

public interface ChatSummaryRepository extends Repository<ChatSummary, Long> {

	Optional<ChatSummary> findById(long roomId);

	ChatSummary save(ChatSummary summary);

	@Query(value = "select id from chat_room where id = :roomId for update", nativeQuery = true)
	Optional<Long> lockRoom(long roomId);
}
