CREATE TABLE attraction (
    id BIGINT NOT NULL AUTO_INCREMENT,
    content_id VARCHAR(30),
    name VARCHAR(200) NOT NULL,
    image_url VARCHAR(2048),
    description LONGTEXT,
    type VARCHAR(30) NOT NULL,
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    address VARCHAR(500) NOT NULL,
    phone_number VARCHAR(100),
    operating_hours VARCHAR(500),
    closed_days VARCHAR(500),
    parking_available BOOLEAN,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_attraction_content_id UNIQUE (content_id)
);
