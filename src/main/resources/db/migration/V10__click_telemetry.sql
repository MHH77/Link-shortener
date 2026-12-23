CREATE TABLE click_visit (
    link_id BIGINT NOT NULL REFERENCES url(id) ON DELETE CASCADE,
    visited_at TIMESTAMP WITH TIME ZONE NOT NULL,
    visitor_id BINARY(32) NOT NULL,
    os VARCHAR(24) NOT NULL,
    device VARCHAR(24) NOT NULL,
    browser VARCHAR(24) NOT NULL,
    referrer VARCHAR(255) NOT NULL
);
CREATE INDEX visit_by_link ON click_visit(link_id,visited_at);
CREATE INDEX visit_retention ON click_visit(visited_at);
