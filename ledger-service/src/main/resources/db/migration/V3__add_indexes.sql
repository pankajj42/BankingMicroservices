-- Unique constraint on idempotency_key already creates an index; add explicit covering indexes
CREATE INDEX idx_transactions_idempotency_key ON transactions (idempotency_key);
CREATE INDEX idx_transactions_user_id         ON transactions (user_id);
CREATE INDEX idx_transactions_account_id      ON transactions (account_id);
CREATE INDEX idx_transactions_status          ON transactions (status);
CREATE INDEX idx_transactions_type            ON transactions (type);
CREATE INDEX idx_transactions_user_status     ON transactions (user_id, status);
CREATE INDEX idx_transactions_user_type       ON transactions (user_id, type);
CREATE INDEX idx_transactions_partner_ref     ON transactions (partner_reference_id) WHERE partner_reference_id IS NOT NULL;

-- transaction_events: look up all events for a transaction efficiently
CREATE INDEX idx_txn_events_transaction_id ON transaction_events (transaction_id);
CREATE INDEX idx_txn_events_created_at     ON transaction_events (created_at);

