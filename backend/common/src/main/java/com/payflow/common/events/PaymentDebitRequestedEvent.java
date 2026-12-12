package com.payflow.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Comando assíncrono: o payment-service pede ao account-service que debite o valor de um pagamento.
 * <p>
 * Routing key: {@code payment.debit.requested}. Consumidor: account-service.
 * O account-service responde com {@link PaymentDebitProcessedEvent}.
 * O {@code paymentId} funciona como chave de idempotência: o mesmo pagamento nunca é debitado duas vezes.
 */
public record PaymentDebitRequestedEvent(
        UUID eventId,
        Instant occurredAt,
        UUID paymentId,
        UUID accountId,
        UUID userId,
        BigDecimal amount,
        String beneficiaryName,
        String description
) implements DomainEvent {
}
