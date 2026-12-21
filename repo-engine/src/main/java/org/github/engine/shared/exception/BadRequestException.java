package org.github.engine.shared.exception;

import org.springframework.http.HttpStatus;

public class BadRequestException extends ApiException {

    public BadRequestException(final String message) {
        super(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message);
    }

    public BadRequestException(final String errorCode, final String message) {
        super(HttpStatus.BAD_REQUEST, errorCode, message);
    }
}
