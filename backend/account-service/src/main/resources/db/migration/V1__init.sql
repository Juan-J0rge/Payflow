-- account-service: contas, ledger (partidas dobradas), idempotência de débitos e outbox.
-- As CHECK constraints são a última linha de defesa: mesmo com bug na aplicação,
-- o banco recusa saldo negativo ou lançamento com valor zero/negativo.

CREATE TABLE accounts (
    id            UUID PRIMARY KEY,
    user_id       UUID          NOT NULL,
    owner_name    VARCHAR(120)  NOT NULL,
    branch        VARCHAR(4)    NOT NULL,
    number        VARCHAR(8)    NOT NULL,
    balance       NUMERIC(19,2) NOT NULL DEFAULT 0,
    status        VARCHAR(20)   NOT NULL,
    status_reason VARCHAR(200),
    version       BIGINT        NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ   NOT NULL,
    updated_at    TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uk_accounts_number UNIQUE (number),
    CONSTRAINT ck_accounts_balance_non_negative CHECK (balance >= 0),
    CONSTRAINT ck_accounts_status CHECK (status IN ('ACTIVE', 'BLOCKED', 'CLOSED'))
);
CREATE INDEX ix_accounts_user ON accounts (user_id);

CREATE TABLE transactions (
    id                     UUID PRIMARY KEY,
    type                   VARCHAR(20)   NOT NULL,
    amount                 NUMERIC(19,2) NOT NULL,
    source_account_id      UUID REFERENCES accounts (id),
    destination_account_id UUID REFERENCES accounts (id),
    payment_id             UUID,
    initiated_by           UUID          NOT NULL,
    idempotency_key        VARCHAR(64),
    description            VARCHAR(140),
    created_at             TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_transactions_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_transactions_type CHECK (type IN ('DEPOSIT', 'TRANSFER', 'PAYMENT')),
    CONSTRAINT uk_transactions_idempotency UNIQUE (initiated_by, idempotency_key)
);
-- Um pagamento gera no máximo uma transação (proteção extra contra débito duplicado).
CREATE UNIQUE INDEX uk_transactions_payment ON transactions (payment_id) WHERE payment_id IS NOT NULL;

CREATE TABLE ledger_entries (
    id                          UUID PRIMARY KEY,
    transaction_id              UUID          NOT NULL REFERENCES transactions (id),
    account_id                  UUID          NOT NULL REFERENCES accounts (id),
    account_number              VARCHAR(8)    NOT NULL,
    direction                   VARCHAR(10)   NOT NULL,
    amount                      NUMERIC(19,2) NOT NULL,
    balance_after               NUMERIC(19,2) NOT NULL,
    counterparty_account_number VARCHAR(8),
    counterparty_name           VARCHAR(120),
    created_at                  TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_ledger_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_ledger_direction CHECK (direction IN ('DEBIT', 'CREDIT'))
);
CREATE INDEX ix_ledger_account_created ON ledger_entries (account_id, created_at DESC);
CREATE INDEX ix_ledger_transaction ON ledger_entries (transaction_id);

CREATE TABLE payment_debits (
    payment_id     UUID PRIMARY KEY,
    account_id     UUID          NOT NULL,
    status         VARCHAR(20)   NOT NULL,
    failure_code   VARCHAR(50),
    failure_reason VARCHAR(200),
    transaction_id UUID REFERENCES transactions (id),
    balance_after  NUMERIC(19,2),
    processed_at   TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_payment_debits_status CHECK (status IN ('SUCCEEDED', 'REJECTED'))
);

CREATE TABLE outbox_events (
    id           UUID PRIMARY KEY,
    event_type   VARCHAR(120) NOT NULL,
    routing_key  VARCHAR(120) NOT NULL,
    aggregate_id UUID         NOT NULL,
    payload      TEXT         NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    published_at TIMESTAMPTZ,
    attempts     INT          NOT NULL DEFAULT 0,
    last_error   VARCHAR(500)
);
CREATE INDEX ix_outbox_pending ON outbox_events (created_at) WHERE published_at IS NULL;
