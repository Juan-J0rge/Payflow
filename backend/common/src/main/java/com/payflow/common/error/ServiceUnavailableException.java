package com.payflow.common.error;

import org.springframework.http.HttpStatus;

/** 503 — uma dependência síncrona (outro microsserviço) não respondeu a tempo ou está fora do ar. */
public class ServiceUnavailableException extends ApiException {

    public ServiceUnavailableException(String code, String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, code, message);
    }
}
