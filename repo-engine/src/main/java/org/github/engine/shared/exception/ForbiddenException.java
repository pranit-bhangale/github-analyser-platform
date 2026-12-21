package org.github.engine.shared.exception;

import org.springframework.http.HttpStatus;

public class ForbiddenException extends ApiException {

    public ForbiddenException(final String message) {
        super(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    public ForbiddenException(final String errorCode, final String message) {
        super(HttpStatus.FORBIDDEN, errorCode, message);
    }
}
