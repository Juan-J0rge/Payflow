package com.payflow.transactions.domain;

/**
 * Direção do ponto de vista do usuário: IN = dinheiro entrou na conta dele, OUT = saiu.
 * (No ledger do account-service isso corresponde a CREDIT e DEBIT.)
 */
public enum MovementDirection {
    IN,
    OUT
}
