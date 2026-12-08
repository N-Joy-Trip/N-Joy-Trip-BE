CREATE TABLE member (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    provider ENUM('GOOGLE') NOT NULL,
    provider_id VARCHAR(255) NOT NULL,
    nickname VARCHAR(30),
    status ENUM('ACTIVATED', 'DEACTIVATED', 'PENDING') NOT NULL,
    role ENUM('ADMIN', 'USER') NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_member_provider UNIQUE (provider, provider_id),
    CONSTRAINT uk_member_nickname UNIQUE (nickname)
);
