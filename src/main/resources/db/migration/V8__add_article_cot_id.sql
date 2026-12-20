ALTER TABLE article ADD COLUMN cot_id VARCHAR(36) NULL;
ALTER TABLE article ADD CONSTRAINT uk_article_cot_id UNIQUE (cot_id);
