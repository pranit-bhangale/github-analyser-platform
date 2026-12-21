package org.github.engine.shared.exception;

import org.springframework.http.HttpStatus;

public class ConflictException extends ApiException {

    public ConflictException(final String message) {
        super(HttpStatus.CONFLICT, "CONFLICT", message);
    }

    public ConflictException(final String errorCode, final String message) {
        super(HttpStatus.CONFLICT, errorCode, message);
    }
}
