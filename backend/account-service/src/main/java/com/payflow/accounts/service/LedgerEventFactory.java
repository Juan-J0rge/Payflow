package com.payflow.accounts.service;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.domain.FinancialTransaction;
import com.payflow.accounts.domain.PaymentDebit;
import com.payflow.common.events.LedgerTransactionCompletedEvent;
import com.payflow.common.events.PaymentDebitProcessedEvent;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Monta os eventos publicados pelo account-service a partir das entidades. */
@Component
public class LedgerEventFactory {

    /**
     * @param accountsById contas envolvidas (para incluir o dono de cada lançamento no evento,
     *                     evitando que os consumidores precisem consultar o account-service).
     */
    public LedgerTransactionCompletedEvent transactionCompleted(FinancialTransaction tx, Map<UUID, Account> accountsById) {
        List<LedgerTransactionCompletedEvent.Entry> entries = tx.getEntries().stream()
                .map(e -> new LedgerTransactionCompletedEvent.Entry(
                        e.getAccountId(),
                        e.getAccountNumber(),
                        accountsById.get(e.getAccountId()).getUserId(),
                        e.getDirection(),
                        e.getAmount(),
                        e.getBalanceAfter(),
                        e.getCounterpartyAccountNumber(),
                        e.getCounterpartyName()))
                .toList();
        return new LedgerTransactionCompletedEvent(
                UUID.randomUUID(),
                Instant.now(),
                tx.getId(),
                tx.getType(),
                tx.getAmount(),
                tx.getDescription(),
                tx.getPaymentId(),
                entries);
    }

    public PaymentDebitProcessedEvent debitProcessed(PaymentDebit debit) {
        return new PaymentDebitProcessedEvent(
                UUID.randomUUID(),
                Instant.now(),
                debit.getPaymentId(),
                debit.isSucceeded(),
                debit.getFailureCode(),
                debit.getFailureReason(),
                debit.getTransactionId(),
                debit.getBalanceAfter());
    }
}
