package com.hourlyhire.shared.exception;

import org.springframework.http.HttpStatus;

/** Base class for expected failures. The message is shown to clients, so keep it safe. */
public class BusinessException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public BusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}