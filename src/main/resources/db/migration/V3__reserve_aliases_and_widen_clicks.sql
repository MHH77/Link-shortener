CREATE TABLE reserved_alias (short_code VARCHAR(255) PRIMARY KEY);
INSERT INTO reserved_alias SELECT short_code FROM url WHERE short_code LIKE '@%';
ALTER TABLE url ALTER COLUMN click_count BIGINT NOT NULL;
CREATE INDEX ix_url_report_queue ON url(moderation_state, id);
