package org.github.engine.auth.internal.security.impl;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.internal.security.TokenResolver;
import org.github.engine.shared.properties.CookieProperties;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Slf4j
@Service
@RequiredArgsConstructor
public final class TokenResolverImpl implements TokenResolver {

    private final CookieProperties properties;

    @Override
    public @Nullable String resolveAccessToken(final HttpServletRequest request) {
        log.trace("Resolving access token cookie from request");
        return extractCookie(request, properties.name().accessTokenName());
    }

    @Override
    public @Nullable String resolveRefreshToken(final HttpServletRequest request) {
        log.trace("Resolving refresh token cookie from request");
        return extractCookie(request, properties.name().refreshTokenName());
    }

    @Override
    public @Nullable String resolveOAuth2AuthRequest(final HttpServletRequest request) {
        log.trace("Resolving OAuth2 authorization request cookie from request");
        return extractCookie(request, properties.name().oauth2AuthRequestName());
    }

    private @Nullable String extractCookie(final HttpServletRequest request, final String cookieName) {
        final Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        return Arrays.stream(cookies)
                .filter(cookie -> cookieName.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> value != null && !value.isBlank())
                .findFirst()
                .orElse(null);
    }
}
