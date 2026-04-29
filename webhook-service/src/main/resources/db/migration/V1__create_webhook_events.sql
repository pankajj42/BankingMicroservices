CREATE TABLE webhook_events (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    source         VARCHAR(50) NOT NULL,
    event_type     VARCHAR(50) NOT NULL,
    raw_payload    TEXT NOT NULL,
    hmac_signature VARCHAR(255),
    status         VARCHAR(20) NOT NULL,
    retry_count    INTEGER NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_webhook_events_status_created_at ON webhook_events (status, created_at);

