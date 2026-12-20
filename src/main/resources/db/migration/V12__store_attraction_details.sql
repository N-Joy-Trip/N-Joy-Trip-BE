ALTER TABLE attraction
    ADD COLUMN details_synced_at TIMESTAMP(6) NULL,
    ADD COLUMN operating_period TEXT,
    ADD COLUMN reservation_guide TEXT,
    ADD COLUMN usage_fee TEXT,
    ADD COLUMN facilities TEXT,
    ADD COLUMN event_start_date TEXT,
    ADD COLUMN event_end_date TEXT,
    ADD COLUMN event_place TEXT;
