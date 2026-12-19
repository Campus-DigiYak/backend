-- V16: Hot-path query performance indexes for deliveries, ledger, payments, and landmarks
CREATE INDEX IF NOT EXISTS idx_delivery_requests_campus_status_created
    ON delivery.delivery_requests (campus_id, status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_delivery_requests_status_created
    ON delivery.delivery_requests (status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_delivery_requests_requester_created
    ON delivery.delivery_requests (requester_user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_ledger_entries_account_created
    ON finance.ledger_entries (account_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_ledger_entries_transaction
    ON finance.ledger_entries (transaction_id);

CREATE INDEX IF NOT EXISTS idx_payment_intents_delivery
    ON finance.payment_intents (delivery_request_id);

CREATE INDEX IF NOT EXISTS idx_campus_landmarks_campus_active_category
    ON campus.campus_landmarks (campus_id, active, category);

-- Ensure Ghana National hub keeps active default zone and broad city landmarks
CREATE INDEX IF NOT EXISTS idx_ledger_transactions_campus_created
    ON finance.ledger_transactions (campus_id, created_at DESC);
