CREATE TABLE trip_proposal (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    trip_id BIGINT NOT NULL,
    base_revision BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL,
    CONSTRAINT fk_trip_proposal_trip FOREIGN KEY (trip_id) REFERENCES trip (id) ON DELETE CASCADE
);

CREATE TABLE trip_proposal_place (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    proposal_id BIGINT NOT NULL,
    proposed BOOLEAN NOT NULL,
    source_place_id BIGINT,
    attraction_id BIGINT NOT NULL,
    attraction_ref_id BIGINT,
    name VARCHAR(200) NOT NULL,
    visit_date DATE,
    start_time TIME(6),
    end_time TIME(6),
    visit_order INT NOT NULL,
    memo VARCHAR(2000),
    reason VARCHAR(500),
    CONSTRAINT fk_proposal_place_proposal FOREIGN KEY (proposal_id) REFERENCES trip_proposal (id) ON DELETE CASCADE,
    CONSTRAINT fk_proposal_place_attraction FOREIGN KEY (attraction_ref_id) REFERENCES attraction (id) ON DELETE SET NULL
);

ALTER TABLE chat_message ADD COLUMN proposal_id BIGINT;
ALTER TABLE chat_message ADD CONSTRAINT uk_chat_message_proposal UNIQUE (proposal_id);
ALTER TABLE chat_message ADD CONSTRAINT fk_chat_message_proposal
    FOREIGN KEY (proposal_id) REFERENCES trip_proposal (id) ON DELETE SET NULL;
