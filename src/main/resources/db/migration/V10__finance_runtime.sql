CREATE SCHEMA IF NOT EXISTS finance;

CREATE TABLE finance.payment_intents (
    id UUID PRIMARY KEY,
    delivery_request_id UUID NOT NULL,
    customer_user_id UUID NOT NULL,
    reference VARCHAR(128) NOT NULL UNIQUE,
    amount_pesewas BIGINT NOT NULL CHECK (amount_pesewas > 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'GHS',
    provider VARCHAR(24) NOT NULL,
    status VARCHAR(24) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    gateway_reference VARCHAR(128),
    checkout_url VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    paid_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_finance_payment_delivery ON finance.payment_intents (delivery_request_id, created_at DESC);
CREATE INDEX idx_finance_payment_customer ON finance.payment_intents (customer_user_id, created_at DESC);

CREATE TABLE finance.ledger_accounts (
    id UUID PRIMARY KEY,
    owner_user_id UUID,
    campus_id UUID,
    account_type VARCHAR(40) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_finance_account_owner_type
    ON finance.ledger_accounts (owner_user_id, account_type)
    WHERE owner_user_id IS NOT NULL;
CREATE UNIQUE INDEX uq_finance_account_system_type
    ON finance.ledger_accounts (account_type)
    WHERE owner_user_id IS NULL;
CREATE INDEX idx_finance_account_campus ON finance.ledger_accounts (campus_id);

CREATE TABLE finance.ledger_transactions (
    id UUID PRIMARY KEY,
    idempotency_key VARCHAR(160) NOT NULL UNIQUE,
    external_reference VARCHAR(128),
    campus_id UUID,
    description VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_finance_ledger_campus_created ON finance.ledger_transactions (campus_id, created_at DESC);

CREATE TABLE finance.ledger_entries (
    id UUID PRIMARY KEY,
    transaction_id UUID NOT NULL REFERENCES finance.ledger_transactions(id),
    account_id UUID NOT NULL REFERENCES finance.ledger_accounts(id),
    entry_type VARCHAR(8) NOT NULL CHECK (entry_type IN ('DEBIT', 'CREDIT')),
    amount_pesewas BIGINT NOT NULL CHECK (amount_pesewas > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_finance_entries_account_created ON finance.ledger_entries (account_id, created_at DESC);
CREATE INDEX idx_finance_entries_transaction ON finance.ledger_entries (transaction_id);

CREATE TABLE finance.payouts (
    id UUID PRIMARY KEY,
    runner_user_id UUID NOT NULL,
    amount_pesewas BIGINT NOT NULL CHECK (amount_pesewas > 0),
    status VARCHAR(20) NOT NULL,
    reference VARCHAR(128) NOT NULL UNIQUE,
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    paid_at TIMESTAMPTZ
);

CREATE INDEX idx_finance_payout_runner_created ON finance.payouts (runner_user_id, created_at DESC);
