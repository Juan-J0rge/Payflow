package com.payflow.payments.domain;

import com.payflow.common.error.ConflictException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Pagamento simulado a um beneficiário externo fictício (ex.: um boleto).
 * O status só muda por {@link #transitionTo}, que aplica a máquina de estados e registra o histórico.
 */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(name = "account_number", nullable = false, length = 8)
    private String accountNumber;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "beneficiary_name", nullable = false, length = 120)
    private String beneficiaryName;

    @Column(name = "bill_code", nullable = false, length = 48)
    private String billCode;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(length = 140)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "failure_reason", length = 200)
    private String failureReason;

    @Column(name = "transaction_id")
    private UUID transactionId;

    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "payment", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC")
    private List<PaymentStatusHistory> history = new ArrayList<>();

    protected Payment() {
    }

    @SuppressWarnings("java:S107")
    public static Payment create(UUID userId, UUID accountId, String accountNumber, String beneficiaryName,
                                 String billCode, BigDecimal amount, String description, String idempotencyKey,
                                 Instant now) {
        Payment p = new Payment();
        p.userId = userId;
        p.accountId = accountId;
        p.accountNumber = accountNumber;
        p.beneficiaryName = beneficiaryName.trim();
        p.billCode = billCode;
        p.amount = amount;
        p.description = description == null || description.isBlank() ? null : description.trim();
        p.idempotencyKey = idempotencyKey;
        p.status = PaymentStatus.PENDING;
        p.createdAt = now;
        p.updatedAt = now;
        p.history.add(new PaymentStatusHistory(p, null, PaymentStatus.PENDING, "Pagamento criado", now));
        return p;
    }

    /** Aplica uma transição; lança 409 se ela não for permitida pela máquina de estados. */
    public void transitionTo(PaymentStatus target, String reason, Instant now) {
        if (!status.canTransitionTo(target)) {
            throw new ConflictException("INVALID_STATUS_TRANSITION",
                    "Não é possível mudar o pagamento de " + status + " para " + target + ".");
        }
        history.add(new PaymentStatusHistory(this, status, target, reason, now));
        status = target;
        updatedAt = now;
    }

    public void complete(UUID transactionId, Instant now) {
        transitionTo(PaymentStatus.COMPLETED, "Débito realizado", now);
        this.transactionId = transactionId;
    }

    public void fail(String reason, Instant now) {
        transitionTo(PaymentStatus.FAILED, reason, now);
        this.failureReason = reason;
    }

    public void cancel(String reason, Instant now) {
        transitionTo(PaymentStatus.CANCELLED, reason, now);
        this.failureReason = reason;
    }

    /** Mesma requisição repetida com a mesma Idempotency-Key? */
    public boolean sameRequestAs(UUID otherAccountId, String otherBillCode, BigDecimal otherAmount) {
        return accountId.equals(otherAccountId) && billCode.equals(otherBillCode) && amount.compareTo(otherAmount) == 0;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getBeneficiaryName() {
        return beneficiaryName;
    }

    public String getBillCode() {
        return billCode;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getDescription() {
        return description;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<PaymentStatusHistory> getHistory() {
        return Collections.unmodifiableList(history);
    }
}
