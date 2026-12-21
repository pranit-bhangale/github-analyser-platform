package org.github.engine.shared.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Map;

@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        @Nullable Map<String, String> fieldErrors
) {
    public static ApiErrorResponse of(
            final int status, final String error, final String code, final String message, final String path
    ) {
        return ApiErrorResponse.builder()
                .timestamp(Instant.now())
                .status(status)
                .error(error)
                .code(code)
                .message(message)
                .path(path)
                .build();
    }

    public static ApiErrorResponse validation(
            final int status, final String error, final String code, final String message,
            final String path, final Map<String, String> fieldErrors
    ) {
        return ApiErrorResponse.builder()
                .timestamp(Instant.now())
                .status(status)
                .error(error)
                .code(code)
                .message(message)
                .path(path)
                .fieldErrors(fieldErrors)
                .build();
    }
}
