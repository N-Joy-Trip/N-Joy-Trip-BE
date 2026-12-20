CREATE TABLE chat_room (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    member_id BIGINT NOT NULL,
    trip_id BIGINT,
    title VARCHAR(100) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_chat_room_member FOREIGN KEY (member_id) REFERENCES member (id),
    CONSTRAINT uk_chat_room_trip UNIQUE (trip_id),
    CONSTRAINT fk_chat_room_trip FOREIGN KEY (trip_id) REFERENCES trip (id) ON DELETE CASCADE
);
CREATE INDEX idx_chat_room_member ON chat_room (member_id, id);

CREATE TABLE chat_message (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    room_id BIGINT NOT NULL,
    question VARCHAR(2000) NOT NULL,
    answer TEXT,
    status VARCHAR(20) NOT NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    next_dispatch_at DATETIME(6) NOT NULL,
    processing_until DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_chat_message_room FOREIGN KEY (room_id) REFERENCES chat_room (id) ON DELETE CASCADE
);
CREATE INDEX idx_chat_message_room ON chat_message (room_id, id);
CREATE INDEX idx_chat_message_dispatch ON chat_message (status, next_dispatch_at, id);
