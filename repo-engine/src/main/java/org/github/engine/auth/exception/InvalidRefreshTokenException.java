package org.github.engine.auth.exception;

import org.github.engine.shared.exception.UnauthorizedException;

public class InvalidRefreshTokenException extends UnauthorizedException {

    public static final String ERROR_CODE = "INVALID_REFRESH_TOKEN";

    public InvalidRefreshTokenException(final String message) {
        super(ERROR_CODE, message);
    }

    public InvalidRefreshTokenException(final String message, final Throwable cause) {
        super(ERROR_CODE, message, cause);
    }
}
