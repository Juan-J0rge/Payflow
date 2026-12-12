package com.payflow.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Publicado pelo account-service sempre que uma movimentação é confirmada no ledger
 * (depósito, transferência ou débito de pagamento).
 * <p>
 * Routing key: {@code account.transaction.completed}.
 * Consumidores: transaction-service (histórico/dashboard) e notification-service.
 * <p>
 * Cada {@link Entry} é um lançamento em uma conta, já com o dono da conta ({@code userId}),
 * para que os consumidores não precisem chamar o account-service de volta.
 */
public record LedgerTransactionCompletedEvent(
        UUID eventId,
        Instant occurredAt,
        UUID transactionId,
        TransactionType type,
        BigDecimal amount,
        String description,
        UUID paymentId,
        List<Entry> entries
) implements DomainEvent {

    public record Entry(
            UUID accountId,
            String accountNumber,
            UUID userId,
            EntryDirection direction,
            BigDecimal amount,
            BigDecimal balanceAfter,
            String counterpartyAccountNumber,
            String counterpartyName
    ) {
    }
}
