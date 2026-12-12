package com.payflow.transactions.domain;

import com.payflow.common.events.TransactionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Uma linha do histórico do usuário (read model).
 * <p>
 * Dados propositalmente <b>desnormalizados</b> (número da conta, nome da contraparte...): o objetivo
 * desta tabela é responder consultas rápido, sem joins nem chamadas a outros serviços.
 * <p>
 * {@code eventKey} identifica de forma única "este evento, nesta conta, nesta direção" e garante
 * idempotência: se o RabbitMQ entregar o mesmo evento duas vezes, a segunda inserção é ignorada.
 * <p>
 * A entidade é imutável depois de criada (histórico não se edita). A gravação é feita por
 * {@code INSERT ... ON CONFLICT DO NOTHING} no repositório; o id é gerado aqui, no Java.
 */
@Entity
@Table(name = "movements")
public class Movement {

    @Id
    private UUID id;

    @Column(name = "event_key", nullable = false, length = 120)
    private String eventKey;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(name = "account_number", length = 20)
    private String accountNumber;

    @Column(name = "reference_id", nullable = false)
    private UUID referenceId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private MovementDirection direction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MovementStatus status;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "counterparty_name", length = 150)
    private String counterpartyName;

    @Column(name = "counterparty_account_number", length = 48)
    private String counterpartyAccountNumber;

    @Column(length = 255)
    private String description;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Movement() {
    }

    @SuppressWarnings("java:S107") // muitos parâmetros: é um registro de leitura, montado só pelo projetor
    public Movement(String eventKey, UUID userId, UUID accountId, String accountNumber, UUID referenceId,
                    TransactionType type, MovementDirection direction, MovementStatus status, BigDecimal amount,
                    String counterpartyName, String counterpartyAccountNumber, String description,
                    Instant occurredAt) {
        this.id = UUID.randomUUID();
        this.eventKey = eventKey;
        this.userId = userId;
        this.accountId = accountId;
        this.accountNumber = accountNumber;
        this.referenceId = referenceId;
        this.type = type;
        this.direction = direction;
        this.status = status;
        this.amount = amount;
        this.counterpartyName = counterpartyName;
        this.counterpartyAccountNumber = counterpartyAccountNumber;
        this.description = description;
        this.occurredAt = occurredAt;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getEventKey() {
        return eventKey;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public UUID getReferenceId() {
        return referenceId;
    }

    public TransactionType getType() {
        return type;
    }

    public MovementDirection getDirection() {
        return direction;
    }

    public MovementStatus getStatus() {
        return status;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCounterpartyName() {
        return counterpartyName;
    }

    public String getCounterpartyAccountNumber() {
        return counterpartyAccountNumber;
    }

    public String getDescription() {
        return description;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
