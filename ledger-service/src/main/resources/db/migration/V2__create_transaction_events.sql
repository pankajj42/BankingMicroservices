-- Immutable append-only audit trail for every state change and significant event
CREATE TABLE transaction_events (
    id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id UUID        NOT NULL REFERENCES transactions (id) ON DELETE CASCADE,
    event_type     VARCHAR(50) NOT NULL,
    from_status    VARCHAR(30),
    to_status      VARCHAR(30),
    payload        JSONB,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

