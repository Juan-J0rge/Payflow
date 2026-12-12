package com.payflow.common.error;

import org.springframework.http.HttpStatus;

/** 404 — também usado quando o recurso existe mas pertence a outro usuário (não revelamos sua existência). */
public class NotFoundException extends ApiException {

    public NotFoundException(String code, String message) {
        super(HttpStatus.NOT_FOUND, code, message);
    }
}
