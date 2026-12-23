ALTER TABLE url ADD COLUMN owner_id UUID REFERENCES account(id);
ALTER TABLE url ADD COLUMN active_from TIMESTAMP WITH TIME ZONE;
ALTER TABLE url ADD COLUMN max_clicks BIGINT CHECK (max_clicks > 0);
ALTER TABLE url ADD COLUMN password_hash VARCHAR(60);
ALTER TABLE url ADD COLUMN ios_url VARCHAR(2048);
ALTER TABLE url ADD COLUMN android_url VARCHAR(2048);
ALTER TABLE url ADD COLUMN desktop_url VARCHAR(2048);
ALTER TABLE url ADD COLUMN fallback_url VARCHAR(2048);
ALTER TABLE url ADD COLUMN enabled BOOLEAN DEFAULT TRUE NOT NULL;
ALTER TABLE url ADD CONSTRAINT one_owner CHECK (workspace_id IS NULL OR owner_id IS NULL);
CREATE INDEX personal_links ON url(owner_id,id);
ALTER TABLE url ADD COLUMN legacy_destination VARCHAR(2048) GENERATED ALWAYS AS
    (CASE WHEN owner_id IS NULL THEN original_url END);
CREATE UNIQUE INDEX unique_legacy_destination ON url(legacy_destination);
DROP INDEX IF EXISTS ux_url_destination;
