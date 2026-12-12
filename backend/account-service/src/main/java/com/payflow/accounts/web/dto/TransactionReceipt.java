package com.payflow.accounts.web.dto;

import com.payflow.accounts.domain.FinancialTransaction;
import com.payflow.accounts.domain.LedgerEntry;
import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Comprovante de uma movimentação, do ponto de vista de quem consulta.
 * {@code viewerSide} indica de que lado o solicitante está (DEBIT = pagou/enviou, CREDIT = recebeu);
 * só esse lado revela o saldo resultante. {@code null} = sem acesso ao saldo.
 */
public record TransactionReceipt(
        UUID transactionId,
        TransactionType type,
        BigDecimal amount,
        String description,
        String sourceAccountNumber,
        String destinationAccountNumber,
        String counterpartyName,
        BigDecimal balanceAfter,
        Instant createdAt
) {

    public static TransactionReceipt of(FinancialTransaction tx, EntryDirection viewerSide) {
        String source = tx.entry(EntryDirection.DEBIT).map(LedgerEntry::getAccountNumber).orElse(null);
        String destination = tx.entry(EntryDirection.CREDIT).map(LedgerEntry::getAccountNumber).orElse(null);
        LedgerEntry viewerEntry = viewerSide == null ? null : tx.entry(viewerSide).orElse(null);
        return new TransactionReceipt(
                tx.getId(),
                tx.getType(),
                tx.getAmount(),
                tx.getDescription(),
                source,
                destination,
                viewerEntry == null ? null : viewerEntry.getCounterpartyName(),
                viewerEntry == null ? null : viewerEntry.getBalanceAfter(),
                tx.getCreatedAt());
    }
}
