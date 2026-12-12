package com.payflow.common.error;

import org.springframework.http.HttpStatus;

/** 409 — conflito com o estado atual do recurso (ex.: transição de status inválida, e-mail já cadastrado). */
public class ConflictException extends ApiException {

    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }
}
