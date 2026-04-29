CREATE TABLE transactions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    idempotency_key VARCHAR(255) NOT NULL UNIQUE,
    account_id      UUID        NOT NULL,
    user_id         UUID        NOT NULL,
    type            VARCHAR(30) NOT NULL,
    status          VARCHAR(30) NOT NULL,
    amount          NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    currency        VARCHAR(3)  NOT NULL DEFAULT 'INR',
    description     VARCHAR(500),
    target_account_id     UUID,
    partner_reference_id  VARCHAR(255),
    callback_url          VARCHAR(500),
    metadata              JSONB,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version         INTEGER     NOT NULL DEFAULT 0
);

