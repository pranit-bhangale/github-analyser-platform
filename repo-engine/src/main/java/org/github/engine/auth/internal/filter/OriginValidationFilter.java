package org.github.engine.auth.internal.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.internal.security.OriginValidator;
import org.github.engine.auth.internal.security.TokenResolver;
import org.github.engine.auth.internal.utility.SecurityResponse;
import org.jspecify.annotations.NullMarked;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * Global CSRF defense-in-depth filter for cookie-authenticated state-changing requests
 * across all modules, plus all {@code /api/v1/auth/**} mutating endpoints.
 * Intentionally not annotated with {@code @Component} so it runs strictly inside
 * Spring Security's filter chain (after CORS) without double servlet registration.
 */
@Slf4j
@RequiredArgsConstructor
@NullMarked
public class OriginValidationFilter extends OncePerRequestFilter {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");
    private static final String AUTH_API_PREFIX = "/api/v1/auth";

    private final OriginValidator originValidator;
    private final TokenResolver tokenResolver;

    @Override
    protected boolean shouldNotFilter(final HttpServletRequest request) {
        if (SAFE_METHODS.contains(request.getMethod())) return true;
        final String path = resolveApplicationPath(request);
        if (path.startsWith(AUTH_API_PREFIX)) return false;
        return tokenResolver.resolveAccessToken(request) == null
                && tokenResolver.resolveRefreshToken(request) == null;
    }

    @Override
    protected void doFilterInternal(
            final HttpServletRequest request, final HttpServletResponse response, final FilterChain filterChain
    ) throws ServletException, IOException {
        if (!originValidator.isAllowed(request)) {
            log.warn("Blocked cross-origin mutating request: {} {}", request.getMethod(), request.getRequestURI());
            SecurityResponse.forbidden(request, response, "Origin not allowed.");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private String resolveApplicationPath(final HttpServletRequest request) {
        final String contextPath = request.getContextPath();
        final String requestUri = request.getRequestURI();
        if (contextPath != null && !contextPath.isEmpty() && requestUri.startsWith(contextPath)) {
            return requestUri.substring(contextPath.length());
        }
        return requestUri;
    }
}
