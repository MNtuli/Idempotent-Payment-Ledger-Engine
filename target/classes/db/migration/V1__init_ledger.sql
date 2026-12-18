CREATE TABLE accounts (
    id             UUID PRIMARY KEY,
    name           VARCHAR(120) NOT NULL,
    account_number VARCHAR(32) NOT NULL UNIQUE,
    balance_cents  BIGINT NOT NULL CHECK (balance_cents >= 0),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE transactions (
    id         UUID PRIMARY KEY,
    reference  VARCHAR(64) NOT NULL UNIQUE,
    status     VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE ledger_entries (
    id             UUID PRIMARY KEY,
    transaction_id UUID NOT NULL REFERENCES transactions(id) ON DELETE RESTRICT,
    account_id     UUID NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
    entry_type     VARCHAR(10) NOT NULL CHECK (entry_type IN ('DEBIT', 'CREDIT')),
    amount_cents   BIGINT NOT NULL CHECK (amount_cents > 0),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_ledger_entries_transaction_id ON ledger_entries(transaction_id);
CREATE INDEX idx_ledger_entries_account_id ON ledger_entries(account_id);