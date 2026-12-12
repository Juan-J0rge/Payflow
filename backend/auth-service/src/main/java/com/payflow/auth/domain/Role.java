package com.payflow.auth.domain;

/** Papéis do sistema. Viram a claim {@code roles} do JWT e as authorities {@code ROLE_*}. */
public enum Role {
    USER,
    ADMIN
}
