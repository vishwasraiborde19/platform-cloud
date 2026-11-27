package com.platform.kms.keys;

import org.springframework.http.HttpStatus;

public class KmsException extends RuntimeException {
    private final HttpStatus status;

    public KmsException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
