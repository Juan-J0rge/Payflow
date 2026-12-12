package com.payflow.accounts.domain;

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
 * Registro de idempotência do consumidor de {@code payment.debit.requested}.
 * <p>
 * O RabbitMQ entrega "pelo menos uma vez": a mesma mensagem pode chegar duas vezes.
 * Guardando o resultado por {@code paymentId} (chave primária), uma reentrega não debita de novo —
 * apenas reenvia o mesmo resultado. Guardar também as recusas impede que um pagamento recusado
 * por falta de saldo seja aprovado numa reentrega posterior (depois de um depósito, por exemplo).
 */
@Entity
@Table(name = "payment_debits")
public class PaymentDebit {

    @Id
    @Column(name = "payment_id")
    private UUID paymentId;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentDebitStatus status;

    @Column(name = "failure_code", length = 50)
    private String failureCode;

    @Column(name = "failure_reason", length = 200)
    private String failureReason;

    @Column(name = "transaction_id")
    private UUID transactionId;

    @Column(name = "balance_after", precision = 19, scale = 2)
    private BigDecimal balanceAfter;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    protected PaymentDebit() {
    }

    private PaymentDebit(UUID paymentId, UUID accountId, PaymentDebitStatus status, String failureCode,
                         String failureReason, UUID transactionId, BigDecimal balanceAfter) {
        this.paymentId = paymentId;
        this.accountId = accountId;
        this.status = status;
        this.failureCode = failureCode;
        this.failureReason = failureReason;
        this.transactionId = transactionId;
        this.balanceAfter = balanceAfter;
        this.processedAt = Instant.now();
    }

    public static PaymentDebit succeeded(UUID paymentId, UUID accountId, UUID transactionId, BigDecimal balanceAfter) {
        return new PaymentDebit(paymentId, accountId, PaymentDebitStatus.SUCCEEDED, null, null, transactionId, balanceAfter);
    }

    public static PaymentDebit rejected(UUID paymentId, UUID accountId, String failureCode, String failureReason) {
        return new PaymentDebit(paymentId, accountId, PaymentDebitStatus.REJECTED, failureCode, failureReason, null, null);
    }

    public boolean isSucceeded() {
        return status == PaymentDebitStatus.SUCCEEDED;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public PaymentDebitStatus getStatus() {
        return status;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
