CREATE TABLE outbox_events (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    webhook_event_id UUID NOT NULL REFERENCES webhook_events (id) ON DELETE CASCADE,
    kafka_topic      VARCHAR(100) NOT NULL,
    payload          TEXT NOT NULL,
    published        BOOLEAN NOT NULL DEFAULT FALSE,
    published_at     TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_outbox_events_published_created_at ON outbox_events (published, created_at);

