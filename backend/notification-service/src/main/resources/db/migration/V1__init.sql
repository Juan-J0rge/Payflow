-- Notificações internas do usuário (alimentadas por eventos do RabbitMQ).

CREATE TABLE notifications (
    id           UUID          PRIMARY KEY,
    -- Chave derivada do fato (ex.: transação + conta + tipo). Garante que reentregas
    -- da mesma mensagem não gerem notificações duplicadas.
    dedup_key    VARCHAR(150)  NOT NULL,
    user_id      UUID          NOT NULL,
    type         VARCHAR(30)   NOT NULL CHECK (type IN ('TRANSFER_SENT', 'TRANSFER_RECEIVED', 'DEPOSIT_COMPLETED',
                                                        'PAYMENT_COMPLETED', 'PAYMENT_FAILED', 'PAYMENT_CANCELLED')),
    title        VARCHAR(120)  NOT NULL,
    message      VARCHAR(500)  NOT NULL,
    reference_id UUID,
    read         BOOLEAN       NOT NULL DEFAULT FALSE,
    read_at      TIMESTAMPTZ,
    created_at   TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uk_notifications_dedup UNIQUE (dedup_key)
);

-- Listagem do usuário (mais recentes primeiro) e contagem de não lidas.
CREATE INDEX ix_notifications_user_created ON notifications (user_id, created_at DESC);
CREATE INDEX ix_notifications_user_unread ON notifications (user_id) WHERE read = FALSE;
