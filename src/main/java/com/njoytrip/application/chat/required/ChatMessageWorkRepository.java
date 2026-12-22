package com.njoytrip.application.chat.required;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;

public interface ChatMessageWorkRepository extends Repository<ChatMessage, Long> {

	Optional<ChatMessage> findById(long id);

	@Query("""
		select m from ChatMessage m where m.room.id = :roomId and m.id < :before and m.status = COMPLETED
		order by m.id desc
		""")
	List<ChatMessage> findRecentCompleted(@Param("roomId") long roomId, @Param("before") long before, Pageable pageable);

	@Query("""
		select m.id from ChatMessage m
		where m.status in (PENDING, PROCESSING) and m.nextDispatchAt <= local datetime
		  and (m.attemptCount > 0 or m.createdAt <= timestampadd(second, :ageOffset, local datetime))
		  and (m.processingUntil is null or m.processingUntil <= local datetime) and m.attemptCount < :maxAttempts
		  and not exists (
		    select previous.id from ChatMessage previous
		    where previous.room.id = m.room.id and previous.id < m.id
		      and previous.status in (PENDING, PROCESSING)
		  )
		order by m.nextDispatchAt, m.id
		""")
	List<Long> findDue(@Param("maxAttempts") int maxAttempts, @Param("ageOffset") int ageOffset, Pageable pageable);

	default List<Long> findDue(int maxAttempts, Pageable pageable) {
		return findDue(maxAttempts, 0, pageable);
	}

	@Transactional
	default int claim(long id, int leaseSeconds, int maxAttempts) {
		if (markProcessing(id, leaseSeconds, maxAttempts) == 0) {
			return 0;
		}
		return findAttemptCount(id);
	}

	@Modifying
	@Query("""
		update ChatMessage m set m.status = PROCESSING,
		  m.processingUntil = timestampadd(second, :seconds, local datetime), m.attemptCount = m.attemptCount + 1
		where m.id = :id and m.attemptCount < :maxAttempts and m.status in (PENDING, PROCESSING)
		  and m.nextDispatchAt <= local datetime
		  and (m.processingUntil is null or m.processingUntil <= local datetime)
		""")
	int markProcessing(@Param("id") long id, @Param("seconds") int leaseSeconds, @Param("maxAttempts") int maxAttempts);

	@Query("select m.attemptCount from ChatMessage m where m.id = :id")
	int findAttemptCount(@Param("id") long id);

	@Transactional
	@Modifying
	@Query("""
		update ChatMessage m set m.status = COMPLETED, m.answer = :answer, m.processingUntil = null
		where m.id = :id and m.status = PROCESSING and m.attemptCount = :attempt
		""")
	int complete(@Param("id") long id, @Param("attempt") int attempt, @Param("answer") String answer);

	@Transactional
	@Modifying
	@Query("""
		update ChatMessage m set m.status = :status,
		  m.processingUntil = null,
		  m.nextDispatchAt = timestampadd(second, :seconds, local datetime)
		where m.id = :id and m.status = PROCESSING and m.attemptCount = :attempt
		""")
	int recordFailure(@Param("id") long id, @Param("attempt") int attempt, @Param("status") ChatMessageStatus status,
		@Param("seconds") int retryAfterSeconds);

	@Query("""
		select m.id from ChatMessage m
		where m.status = PROCESSING and m.processingUntil <= local datetime and m.attemptCount >= :maxAttempts
		order by m.id
		""")
	List<Long> findExpiredIds(@Param("maxAttempts") int maxAttempts, Pageable pageable);

	@Transactional
	@Modifying
	@Query("""
		update ChatMessage m set m.status = FAILED, m.processingUntil = null
		where m.id = :id and m.status = PROCESSING
		  and m.processingUntil <= local datetime and m.attemptCount >= :maxAttempts
		""")
	int failExpired(@Param("id") long id, @Param("maxAttempts") int maxAttempts);
}
