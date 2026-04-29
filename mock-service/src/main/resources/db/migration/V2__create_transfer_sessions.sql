CREATE TABLE transfer_sessions (
    id UUID PRIMARY KEY,
    from_account_ref VARCHAR(255) NOT NULL,
    to_account_ref VARCHAR(255) NOT NULL,
    amount NUMERIC(19,2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED')),
    callback_url VARCHAR(500),
    forced_status VARCHAR(20) CHECK (forced_status IN ('SUCCESS', 'FAILED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

