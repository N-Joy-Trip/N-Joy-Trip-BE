package com.njoytrip.application.chat.required;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;

public interface ChatMessageRepository extends Repository<ChatMessage, Long> {

	ChatMessage save(ChatMessage message);

	Optional<ChatMessage> findByIdAndRoom_Id(long id, long roomId);

	boolean existsByRoom_IdAndStatusIn(long roomId, Collection<ChatMessageStatus> statuses);

	List<ChatMessage> findByRoom_IdAndIdLessThanOrderByIdDesc(long roomId, long before, Pageable pageable);
}
