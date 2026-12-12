-- payment-service: pagamentos, histórico de status e outbox.

CREATE TABLE payments (
    id               UUID PRIMARY KEY,
    account_id       UUID          NOT NULL,
    account_number   VARCHAR(8)    NOT NULL,
    user_id          UUID          NOT NULL,
    beneficiary_name VARCHAR(120)  NOT NULL,
    bill_code        VARCHAR(48)   NOT NULL,
    amount           NUMERIC(19,2) NOT NULL,
    description      VARCHAR(140),
    status           VARCHAR(20)   NOT NULL,
    failure_reason   VARCHAR(200),
    transaction_id   UUID,
    idempotency_key  VARCHAR(64)   NOT NULL,
    version          BIGINT        NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ   NOT NULL,
    updated_at       TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_payments_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_payments_status CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 'CANCELLED')),
    CONSTRAINT uk_payments_idempotency UNIQUE (user_id, idempotency_key)
);
CREATE INDEX ix_payments_user_status_created ON payments (user_id, status, created_at DESC);
CREATE INDEX ix_payments_user_created ON payments (user_id, created_at DESC);
-- Job de expiração: busca PENDING antigos.
CREATE INDEX ix_payments_pending_created ON payments (created_at) WHERE status = 'PENDING';

CREATE TABLE payment_status_history (
    id          UUID PRIMARY KEY,
    payment_id  UUID         NOT NULL REFERENCES payments (id),
    from_status VARCHAR(20),
    to_status   VARCHAR(20)  NOT NULL,
    reason      VARCHAR(200),
    changed_at  TIMESTAMPTZ  NOT NULL
);
CREATE INDEX ix_payment_history_payment ON payment_status_history (payment_id, changed_at);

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
