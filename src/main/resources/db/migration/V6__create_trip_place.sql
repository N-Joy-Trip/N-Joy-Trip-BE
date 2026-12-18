CREATE TABLE trip_place (
    id BIGINT NOT NULL AUTO_INCREMENT,
    trip_id BIGINT NOT NULL,
    attraction_id BIGINT NOT NULL,
    visit_date DATE,
    visit_order INT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,

    PRIMARY KEY (id),

    CONSTRAINT fk_trip_place_trip
        FOREIGN KEY (trip_id)
        REFERENCES trip (id) ON DELETE CASCADE,

    CONSTRAINT fk_trip_place_attraction
        FOREIGN KEY (attraction_id)
        REFERENCES attraction (id) ON DELETE RESTRICT,

    CONSTRAINT chk_trip_place_visit_order
        CHECK (visit_order >= 1),

    INDEX idx_trip_place_trip_date_order (trip_id, visit_date, visit_order)
);