package com.payflow.transactions.web.dto;

import com.payflow.common.events.TransactionType;
import com.payflow.transactions.domain.Movement;
import com.payflow.transactions.domain.MovementDirection;
import com.payflow.transactions.domain.MovementStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record MovementResponse(
        UUID id,
        UUID referenceId,
        UUID accountId,
        String accountNumber,
        TransactionType type,
        MovementDirection direction,
        MovementStatus status,
        BigDecimal amount,
        String counterpartyName,
        String counterpartyAccountNumber,
        String description,
        Instant occurredAt
) {

    public static MovementResponse from(Movement m) {
        return new MovementResponse(m.getId(), m.getReferenceId(), m.getAccountId(), m.getAccountNumber(),
                m.getType(), m.getDirection(), m.getStatus(), m.getAmount(), m.getCounterpartyName(),
                m.getCounterpartyAccountNumber(), m.getDescription(), m.getOccurredAt());
    }
}
