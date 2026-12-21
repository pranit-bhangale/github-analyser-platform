package org.github.engine.shared.exception;

import org.springframework.http.HttpStatus;

public class UnauthorizedException extends ApiException {

    public UnauthorizedException(final String message) {
        super(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message);
    }

    public UnauthorizedException(final String errorCode, final String message) {
        super(HttpStatus.UNAUTHORIZED, errorCode, message);
    }

    public UnauthorizedException(final String errorCode, final String message, final Throwable cause) {
        super(HttpStatus.UNAUTHORIZED, errorCode, message, cause);
    }
}
