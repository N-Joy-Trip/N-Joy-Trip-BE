package com.njoytrip.adapter.integration.search;

import java.sql.Timestamp;
import java.time.Instant;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClientException;

import com.njoytrip.application.attraction.AttractionSearchChanged;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "attraction.search.enabled", havingValue = "true")
class AttractionSearchOutbox {

	private final JdbcClient jdbcClient;
	private final ElasticsearchAttractionIndexer indexer;

	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	public void enqueue(AttractionSearchChanged changed) {
		jdbcClient.sql("INSERT INTO attraction_search_outbox (attraction_id) VALUES (:attractionId)")
			.param("attractionId", changed.attractionId()).update();
	}

	@Scheduled(fixedDelayString = "${attraction.search.outbox.poll-interval:1s}",
		initialDelayString = "${attraction.search.outbox.poll-interval:1s}", scheduler = "attractionSearchScheduler")
	public void publishPending() {
		var pending = jdbcClient.sql("""
			SELECT id, attraction_id FROM attraction_search_outbox
			WHERE next_attempt_at <= CURRENT_TIMESTAMP(6)
			ORDER BY next_attempt_at, id LIMIT 50
			""").query((row, position) -> new Pending(row.getLong("id"), row.getLong("attraction_id"))).list();

		for (Pending change : pending) {
			try {
				if (!indexer.synchronize(change.attractionId())) {
					return;
				}
				jdbcClient.sql("DELETE FROM attraction_search_outbox WHERE id = :id").param("id", change.id()).update();
			} catch (RestClientException exception) {
				jdbcClient.sql("""
					UPDATE attraction_search_outbox
					SET failure_count = failure_count + 1, next_attempt_at = :retryAt WHERE id = :id
					""").param("id", change.id()).param("retryAt", Timestamp.from(Instant.now().plusSeconds(5))).update();
				log.warn("관광지 검색 반영 실패 outboxId={} attractionId={}", change.id(), change.attractionId(), exception);
				return;
			}
		}
	}

	private record Pending(long id, long attractionId) {
	}
}
