package com.payflow.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Publicado pelo payment-service quando um pagamento chega a um estado final
 * (COMPLETED, FAILED ou CANCELLED).
 * <p>
 * Routing key: {@code payment.status.changed}.
 * Consumidores: notification-service e transaction-service (para registrar pagamentos falhos/cancelados
 * no histórico — os concluídos já chegam pelo ledger).
 * Status trafegam como texto para não acoplar os consumidores ao enum interno do payment-service.
 */
public record PaymentStatusChangedEvent(
        UUID eventId,
        Instant occurredAt,
        UUID paymentId,
        UUID userId,
        UUID accountId,
        String accountNumber,
        BigDecimal amount,
        String beneficiaryName,
        String fromStatus,
        String toStatus,
        String reason
) implements DomainEvent {
}
