-- V2: transactional outbox.

-- Events are written here in the same transaction as the business change, then relayed to Kafka.
-- This avoids the dual-write problem (DB commit succeeds but the Kafka send fails, or vice versa).
CREATE TABLE outbox_events (
    id           UUID PRIMARY KEY,
    topic        VARCHAR(200)  NOT NULL,
    message_key  VARCHAR(200)  NOT NULL,
    payload      TEXT          NOT NULL,
    created_at   TIMESTAMPTZ   NOT NULL,
    published_at TIMESTAMPTZ,
    attempts     INT           NOT NULL DEFAULT 0,
    last_error   VARCHAR(1000)
);
-- Partial index: the relay only ever scans unpublished rows, which stay few.
CREATE INDEX idx_outbox_unpublished ON outbox_events (created_at) WHERE published_at IS NULL;
