package com.payflow.accounts.domain;

/**
 * ACTIVE: opera normalmente. BLOCKED: só consulta (bloqueio administrativo).
 * CLOSED: encerrada pelo titular, irreversível.
 */
public enum AccountStatus {
    ACTIVE,
    BLOCKED,
    CLOSED
}
