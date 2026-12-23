package com.njoytrip.application.chat.required;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.chat.TripContext;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.ChatRecommendation;
import com.njoytrip.domain.chat.ChatReplyReference;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;
import com.njoytrip.domain.trip.TripProposal;

public interface ChatMessageWorkRepository extends Repository<ChatMessage, Long> {

	Optional<ChatMessage> findById(long id);

	@Query("""
		select m from ChatMessage m join fetch m.room r join fetch r.trip t
		where m.id = :messageId and r.memberId = t.memberId
		""")
	Optional<ChatMessage> findWithOwnedTrip(long messageId);

	@Query("select m.room.memberId from ChatMessage m where m.id = :id and m.room.trip.id = :tripId")
	Optional<Long> findRoomOwner(long id, long tripId);

	@Query("""
		select p.id, a.id, a.name, p.visitDate, p.visitOrder, p.memo
		from TripPlace p join p.attraction a
		where p.trip.id = :planId
		order by p.visitDate asc nulls last, p.visitOrder asc
		""")
	List<TripContext.Visit> findVisits(long planId);

	@Query("""
		select m from ChatMessage m where m.room.id = :roomId and m.id < :before and m.status = COMPLETED
		order by m.id desc
		""")
	List<ChatMessage> findRecentCompleted(@Param("roomId") long roomId, @Param("before") long before, Pageable pageable);

	@Query("""
		select m from ChatMessage m where m.room.id = :roomId and m.id < :before and m.status = COMPLETED
		and (m.replyReference is not null or m.recommendations is not null) order by m.id desc
		""")
	List<ChatMessage> findRecentRepliesWithPlaces(long roomId, long before, Pageable pageable);

	@Query("""
		select m from ChatMessage m where m.room.id = :roomId and m.id > :after
		and m.id <= :through and m.status = COMPLETED order by m.id
		""")
	List<ChatMessage> findCompletedAfter(long roomId, long after, long through, Pageable pageable);

	@Query("""
		select count(m) > 0 from ChatMessage m where m.room.id = :roomId and m.id <= :through
		and m.status in (PENDING, PROCESSING)
		""")
	boolean existsUnfinishedBefore(long roomId, long through);


	@Query("""
		select m.id from ChatMessage m
		where m.status in (PENDING, PROCESSING) and m.nextDispatchAt <= local datetime
		  and (m.processingUntil is null or m.processingUntil <= local datetime) and m.attemptCount < :maxAttempts
		  and not exists (
		    select previous.id from ChatMessage previous
		    where previous.room.id = m.room.id and previous.id < m.id
		      and previous.status in (PENDING, PROCESSING)
		  )
		order by m.nextDispatchAt, m.id
		""")
	List<Long> findDue(@Param("maxAttempts") int maxAttempts, Pageable pageable);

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

	default int complete(long id, int attempt, String answer) {
		return complete(id, attempt, answer, false, null, null);
	}

	@Transactional
	@Modifying
	@Query("""
		update ChatMessage m set m.status = COMPLETED, m.answer = :answer, m.processingUntil = null,
		  m.memoAnswer = :memoAnswer, m.itineraryContext = :itineraryContext, m.replyReference = :reference
		where m.id = :id and m.status = PROCESSING and m.attemptCount = :attempt
		""")
	int complete(long id, int attempt, String answer, boolean memoAnswer, String itineraryContext, ChatReplyReference reference);

	default int completeWithRecommendations(long id, int attempt, String answer, List<ChatRecommendation> recommendations) {
		return completeWithRecommendations(id, attempt, answer, recommendations, null);
	}

	@Transactional
	@Modifying
	@Query("""
		update ChatMessage m set m.status = COMPLETED, m.answer = :answer, m.processingUntil = null,
		  m.recommendations = :recommendations, m.replyReference = :reference
		where m.id = :id and m.status = PROCESSING and m.attemptCount = :attempt
		""")
	int completeWithRecommendations(long id, int attempt, String answer, List<ChatRecommendation> recommendations,
		ChatReplyReference reference);

	@Modifying
	@Query("""
		update ChatMessage m set m.status = COMPLETED, m.answer = :answer, m.processingUntil = null, m.proposal = :proposal
		where m.id = :id and m.status = PROCESSING and m.attemptCount = :attempt
		""")
	int completeWithProposal(long id, int attempt, String answer, TripProposal proposal);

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
