package com.payflow.accounts.web.dto;

import com.payflow.accounts.domain.LedgerEntry;
import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Uma linha do extrato da conta (um lançamento do ledger). */
public record StatementEntryResponse(
        UUID entryId,
        UUID transactionId,
        TransactionType type,
        EntryDirection direction,
        BigDecimal amount,
        BigDecimal balanceAfter,
        String counterpartyAccountNumber,
        String counterpartyName,
        String description,
        Instant createdAt
) {

    public static StatementEntryResponse from(LedgerEntry e) {
        return new StatementEntryResponse(
                e.getId(),
                e.getTransaction().getId(),
                e.getTransaction().getType(),
                e.getDirection(),
                e.getAmount(),
                e.getBalanceAfter(),
                e.getCounterpartyAccountNumber(),
                e.getCounterpartyName(),
                e.getTransaction().getDescription(),
                e.getCreatedAt());
    }
}
