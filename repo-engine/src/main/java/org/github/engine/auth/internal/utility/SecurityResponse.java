package org.github.engine.auth.internal.utility;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.github.engine.shared.exception.ApiErrorResponse;
import org.github.engine.shared.json.JsonSupport;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.util.Objects;

public final class SecurityResponse {

    private SecurityResponse() {
        throw new UnsupportedOperationException("Utility class");
    }

    public static void unauthorized(
            final HttpServletRequest request, final HttpServletResponse response, final String message
    ) throws IOException {
        writeError(request, response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message);
    }

    public static void forbidden(
            final HttpServletRequest request, final HttpServletResponse response, final String message
    ) throws IOException {
        writeError(request, response, HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    private static void writeError(
            final HttpServletRequest request,
            final HttpServletResponse response,
            final HttpStatus status,
            final String code,
            final String message
    ) throws IOException {
        Objects.requireNonNull(request, "Request must not be null.");
        Objects.requireNonNull(response, "Response must not be null.");
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        final ApiErrorResponse body = ApiErrorResponse.of(
                status.value(),
                status.getReasonPhrase(),
                code,
                message,
                request.getRequestURI()
        );
        JsonSupport.MAPPER.writeValue(response.getOutputStream(), body);
    }
}
