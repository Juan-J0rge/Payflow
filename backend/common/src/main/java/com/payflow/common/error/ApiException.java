package com.payflow.common.error;

import org.springframework.http.HttpStatus;

/**
 * Exceção base para erros de negócio que devem virar uma resposta HTTP controlada.
 * O {@code code} é um identificador estável (ex.: INSUFFICIENT_FUNDS) que o frontend
 * pode usar sem depender do texto da mensagem.
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    protected ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
