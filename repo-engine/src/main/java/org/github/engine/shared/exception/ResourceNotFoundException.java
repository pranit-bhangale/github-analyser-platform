package org.github.engine.shared.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(final String message) {
        super(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", message);
    }

    public ResourceNotFoundException(final String errorCode, final String message) {
        super(HttpStatus.NOT_FOUND, errorCode, message);
    }
}
