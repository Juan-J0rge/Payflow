package com.payflow.common.error;

import org.springframework.http.HttpStatus;

/** 422 — a requisição é válida sintaticamente, mas viola uma regra de negócio (ex.: saldo insuficiente). */
public class BusinessRuleException extends ApiException {

    public BusinessRuleException(String code, String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
    }
}
