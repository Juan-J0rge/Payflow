package com.payflow.common.error;

import org.springframework.http.HttpStatus;

/** 429 — limite de tentativas excedido (ex.: login bloqueado temporariamente). */
public class TooManyRequestsException extends ApiException {

    public TooManyRequestsException(String code, String message) {
        super(HttpStatus.TOO_MANY_REQUESTS, code, message);
    }
}
