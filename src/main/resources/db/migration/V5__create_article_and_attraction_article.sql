CREATE TABLE article (
    id BIGINT NOT NULL AUTO_INCREMENT,
    url VARCHAR(512) NOT NULL,
    title VARCHAR(300) NOT NULL,
    image_url VARCHAR(2048),
    published_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_article_url UNIQUE (url)
);

CREATE TABLE attraction_article (
    id BIGINT NOT NULL AUTO_INCREMENT,
    attraction_id BIGINT NOT NULL,
    article_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_attraction_article_attraction FOREIGN KEY (attraction_id)
        REFERENCES attraction (id) ON DELETE CASCADE,
    CONSTRAINT fk_attraction_article_article FOREIGN KEY (article_id) REFERENCES article (id),
    CONSTRAINT uk_attraction_article_pair UNIQUE (attraction_id, article_id),
    INDEX idx_attraction_article_article (article_id)
);
