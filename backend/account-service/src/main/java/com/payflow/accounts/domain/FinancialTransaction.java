package com.payflow.accounts.domain;

import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.TransactionType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * O "o quê" de uma movimentação (tabela {@code transactions}).
 * O efeito em cada conta fica nos {@link LedgerEntry} (partidas dobradas):
 * depósito = 1 CREDIT; transferência = 1 DEBIT + 1 CREDIT; pagamento = 1 DEBIT.
 * Registros imutáveis: nunca são editados nem apagados.
 */
@Entity
@Table(name = "transactions")
public class FinancialTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType type;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "source_account_id")
    private UUID sourceAccountId;

    @Column(name = "destination_account_id")
    private UUID destinationAccountId;

    @Column(name = "payment_id")
    private UUID paymentId;

    @Column(name = "initiated_by", nullable = false)
    private UUID initiatedBy;

    @Column(name = "idempotency_key", length = 64)
    private String idempotencyKey;

    @Column(length = 140)
    private String description;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "transaction", cascade = CascadeType.ALL)
    private List<LedgerEntry> entries = new ArrayList<>();

    protected FinancialTransaction() {
    }

    private FinancialTransaction(TransactionType type, BigDecimal amount, UUID sourceAccountId,
                                 UUID destinationAccountId, UUID paymentId, UUID initiatedBy,
                                 String idempotencyKey, String description) {
        this.type = type;
        this.amount = amount;
        this.sourceAccountId = sourceAccountId;
        this.destinationAccountId = destinationAccountId;
        this.paymentId = paymentId;
        this.initiatedBy = initiatedBy;
        this.idempotencyKey = idempotencyKey;
        this.description = description;
        this.createdAt = Instant.now();
    }

    public static FinancialTransaction deposit(UUID accountId, BigDecimal amount, UUID initiatedBy,
                                               String idempotencyKey, String description) {
        return new FinancialTransaction(TransactionType.DEPOSIT, amount, null, accountId, null,
                initiatedBy, idempotencyKey, description);
    }

    public static FinancialTransaction transfer(UUID sourceId, UUID destinationId, BigDecimal amount,
                                                UUID initiatedBy, String idempotencyKey, String description) {
        return new FinancialTransaction(TransactionType.TRANSFER, amount, sourceId, destinationId, null,
                initiatedBy, idempotencyKey, description);
    }

    public static FinancialTransaction payment(UUID sourceId, UUID paymentId, BigDecimal amount,
                                               UUID initiatedBy, String description) {
        return new FinancialTransaction(TransactionType.PAYMENT, amount, sourceId, null, paymentId,
                initiatedBy, null, description);
    }

    /**
     * Registra o lançamento de uma conta. Deve ser chamado DEPOIS de debitar/creditar a conta,
     * pois guarda o saldo resultante ({@code balanceAfter}) para o extrato.
     */
    public LedgerEntry addEntry(Account account, EntryDirection direction,
                                String counterpartyAccountNumber, String counterpartyName) {
        LedgerEntry entry = new LedgerEntry(this, account, direction, amount,
                counterpartyAccountNumber, counterpartyName, createdAt);
        entries.add(entry);
        return entry;
    }

    /** Mesma operação repetida com a mesma Idempotency-Key? */
    public boolean matches(TransactionType otherType, UUID otherSource, UUID otherDestination, BigDecimal otherAmount) {
        return type == otherType
                && java.util.Objects.equals(sourceAccountId, otherSource)
                && java.util.Objects.equals(destinationAccountId, otherDestination)
                && amount.compareTo(otherAmount) == 0;
    }

    public Optional<LedgerEntry> entry(EntryDirection direction) {
        return entries.stream().filter(e -> e.getDirection() == direction).findFirst();
    }

    public UUID getId() {
        return id;
    }

    public TransactionType getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public UUID getSourceAccountId() {
        return sourceAccountId;
    }

    public UUID getDestinationAccountId() {
        return destinationAccountId;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public UUID getInitiatedBy() {
        return initiatedBy;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getDescription() {
        return description;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<LedgerEntry> getEntries() {
        return Collections.unmodifiableList(entries);
    }
}
