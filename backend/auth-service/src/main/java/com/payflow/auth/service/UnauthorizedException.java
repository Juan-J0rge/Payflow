package com.payflow.auth.service;

import com.payflow.common.error.ApiException;
import org.springframework.http.HttpStatus;

/** 401 — credenciais ou refresh token inválidos. */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(String code, String message) {
        super(HttpStatus.UNAUTHORIZED, code, message);
    }
}
