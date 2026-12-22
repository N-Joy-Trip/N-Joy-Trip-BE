CREATE TABLE chat_summary (
    room_id BIGINT NOT NULL PRIMARY KEY,
    summary TEXT NOT NULL,
    last_summarized_message_id BIGINT NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_chat_summary_room FOREIGN KEY (room_id) REFERENCES chat_room (id) ON DELETE CASCADE
);
