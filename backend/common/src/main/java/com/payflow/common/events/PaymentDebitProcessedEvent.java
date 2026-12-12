package com.payflow.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Resposta do account-service ao {@link PaymentDebitRequestedEvent}.
 * <p>
 * Routing key: {@code payment.debit.processed}. Consumidor: payment-service.
 * {@code success=false} traz {@code failureCode} (ex.: INSUFFICIENT_FUNDS, ACCOUNT_NOT_ACTIVE).
 */
public record PaymentDebitProcessedEvent(
        UUID eventId,
        Instant occurredAt,
        UUID paymentId,
        boolean success,
        String failureCode,
        String failureReason,
        UUID transactionId,
        BigDecimal balanceAfter
) implements DomainEvent {
}
