package com.payflow.transactions.domain;

/**
 * Status exibido no histórico. Movimentações do ledger são sempre COMPLETED;
 * FAILED e CANCELLED vêm de pagamentos que não chegaram a debitar a conta.
 */
public enum MovementStatus {
    COMPLETED,
    FAILED,
    CANCELLED
}
