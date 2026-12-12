-- Read model do histórico de movimentações (alimentado por eventos do RabbitMQ).

CREATE TABLE movements (
    id                          UUID           PRIMARY KEY,
    event_key                   VARCHAR(120)   NOT NULL,
    user_id                     UUID           NOT NULL,
    account_id                  UUID           NOT NULL,
    account_number              VARCHAR(20),
    reference_id                UUID           NOT NULL,
    type                        VARCHAR(20)    NOT NULL CHECK (type IN ('DEPOSIT', 'TRANSFER', 'PAYMENT')),
    direction                   VARCHAR(3)     NOT NULL CHECK (direction IN ('IN', 'OUT')),
    status                      VARCHAR(20)    NOT NULL CHECK (status IN ('COMPLETED', 'FAILED', 'CANCELLED')),
    amount                      NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    counterparty_name           VARCHAR(150),
    counterparty_account_number VARCHAR(48),
    description                 VARCHAR(255),
    occurred_at                 TIMESTAMPTZ    NOT NULL,
    created_at                  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    -- Idempotência do consumidor: o mesmo evento nunca gera duas linhas.
    CONSTRAINT uk_movements_event_key UNIQUE (event_key)
);

-- Histórico paginado do usuário, mais recentes primeiro (consulta principal).
CREATE INDEX ix_movements_user_occurred ON movements (user_id, occurred_at DESC);

-- Filtros por tipo e status.
CREATE INDEX ix_movements_user_type_status ON movements (user_id, type, status);
