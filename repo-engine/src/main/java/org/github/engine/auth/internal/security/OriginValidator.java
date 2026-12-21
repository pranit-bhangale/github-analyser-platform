package org.github.engine.auth.internal.security;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.github.engine.shared.properties.CorsProperties;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Defense-in-depth CSRF check for cookie-authenticated state-changing endpoints
 * ({@code /refresh}, {@code /logout}, {@code /logout-all}).
 */
@Component
@RequiredArgsConstructor
public class OriginValidator {

    private final CorsProperties corsProperties;

    public boolean isAllowed(final HttpServletRequest request) {
        final String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin != null && !origin.isBlank()) return isOriginAllowed(origin);
        final String referer = request.getHeader(HttpHeaders.REFERER);
        if (referer != null && !referer.isBlank()) {
            final String refererOrigin = extractOrigin(referer);
            return refererOrigin != null && isOriginAllowed(refererOrigin);
        }
        return true;
    }

    private boolean isOriginAllowed(final String candidate) {
        final String normalizedCandidate = stripTrailingSlash(candidate);
        final Set<String> allowed = corsProperties.allowedOrigins()
                .stream()
                .map(this::stripTrailingSlash)
                .collect(Collectors.toSet());
        return allowed.contains(normalizedCandidate);
    }

    private @Nullable String extractOrigin(final String url) {
        try {
            final URI uri = URI.create(url);
            if (uri.getScheme() == null || uri.getHost() == null) return null;
            final int port = uri.getPort();
            return port == -1
                    ? uri.getScheme() + "://" + uri.getHost()
                    : uri.getScheme() + "://" + uri.getHost() + ":" + port;
        } catch (final IllegalArgumentException ex) {
            return null;
        }
    }

    private String stripTrailingSlash(final String value) {
        final String trimmed = value.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
