package com.payflow.common.events;

/** Tipos de movimentação financeira registrados no ledger do account-service. */
public enum TransactionType {
    DEPOSIT,
    TRANSFER,
    PAYMENT
}
