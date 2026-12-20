CREATE TABLE attraction_search_outbox (
    id BIGINT NOT NULL AUTO_INCREMENT,
    attraction_id BIGINT NOT NULL,
    next_attempt_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    failure_count INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    INDEX idx_attraction_search_outbox_due (next_attempt_at, id)
);
