CREATE TABLE users
(
    id                  UUID        NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    email               VARCHAR(255) NOT NULL UNIQUE,
    password_hash       VARCHAR(255),
    email_verified      BOOLEAN     NOT NULL DEFAULT FALSE,
    auth_provider       VARCHAR(20) NOT NULL DEFAULT 'LOCAL',
    provider_subject_id VARCHAR(255),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version             INTEGER     NOT NULL DEFAULT 0
);

CREATE INDEX idx_users_email ON users (email);

