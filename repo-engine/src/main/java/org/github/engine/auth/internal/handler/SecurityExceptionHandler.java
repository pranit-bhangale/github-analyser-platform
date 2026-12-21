package org.github.engine.auth.internal.handler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.internal.utility.SecurityResponse;
import org.jspecify.annotations.NullMarked;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Handles both unauthenticated (401) and forbidden (403) security filter failures
 * with the unified {@code ApiErrorResponse} JSON contract.
 */
@Slf4j
@Component
@NullMarked
public class SecurityExceptionHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    @Override
    public void commence(
            final HttpServletRequest request, final HttpServletResponse response, final AuthenticationException authException
    ) throws IOException {
        log.debug("Unauthorized request to {}: {}", request.getRequestURI(), authException.getMessage());
        SecurityResponse.unauthorized(request, response, "Authentication is required.");
    }

    @Override
    public void handle(
            final HttpServletRequest request, final HttpServletResponse response, final AccessDeniedException accessDeniedException
    ) throws IOException {
        log.debug("Forbidden request to {}: {}", request.getRequestURI(), accessDeniedException.getMessage());
        SecurityResponse.forbidden(request, response, "Access denied.");
    }
}
