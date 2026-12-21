package org.github.engine.auth.internal.security.impl;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.github.engine.auth.internal.security.CookieService;
import org.github.engine.auth.model.TokenPair;
import org.github.engine.shared.properties.CookieProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
@RequiredArgsConstructor
public final class CookieServiceImpl implements CookieService {

    private final CookieProperties properties;

    @Override
    public void attachAccessTokenCookie(final HttpServletResponse response, final String value, final Duration maxAge) {
        addCookie(response, properties.name().accessTokenName(), value, ACCESS_COOKIE_PATH, nonNegative(maxAge),
                properties.cookieSameSite());
    }

    @Override
    public void attachRefreshTokenCookie(final HttpServletResponse response, final String value, final Duration maxAge) {
        addCookie(response, properties.name().refreshTokenName(), value, REFRESH_COOKIE_PATH, nonNegative(maxAge),
                properties.cookieSameSite());
    }

    @Override
    public void attachOAuth2AuthRequestCookie(
            final HttpServletResponse response, final String value, final Duration maxAge
    ) {
        addCookie(response, properties.name().oauth2AuthRequestName(), value, OAUTH2_AUTH_REQUEST_COOKIE_PATH,
                nonNegative(maxAge), "Lax");
    }

    @Override
    public void attachTokenPair(final HttpServletResponse response, final TokenPair tokenPair) {
        final Instant now = Instant.now();
        attachAccessTokenCookie(response, tokenPair.accessToken(), Duration.between(now, tokenPair.accessTokenExpiresAt()));
        attachRefreshTokenCookie(response, tokenPair.refreshToken(), Duration.between(now, tokenPair.refreshTokenExpiresAt()));
        addNoStoreHeaders(response);
    }

    @Override
    public void clearAccessTokenCookie(final HttpServletResponse response) {
        addCookie(response, properties.name().accessTokenName(), "", ACCESS_COOKIE_PATH, Duration.ZERO,
                properties.cookieSameSite());
    }

    @Override
    public void clearRefreshTokenCookie(final HttpServletResponse response) {
        addCookie(response, properties.name().refreshTokenName(), "", REFRESH_COOKIE_PATH, Duration.ZERO,
                properties.cookieSameSite());
    }

    @Override
    public void clearOAuth2AuthRequestCookie(final HttpServletResponse response) {
        addCookie(response, properties.name().oauth2AuthRequestName(), "", OAUTH2_AUTH_REQUEST_COOKIE_PATH,
                Duration.ZERO, "Lax");
    }

    @Override
    public void clearAuthCookies(final HttpServletResponse response) {
        clearAccessTokenCookie(response);
        clearRefreshTokenCookie(response);
        addNoStoreHeaders(response);
    }

    @Override
    public void addNoStoreHeaders(final HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate, max-age=0");
        response.setHeader(HttpHeaders.PRAGMA, "no-cache");
        response.setHeader(HttpHeaders.EXPIRES, "0");
    }

    private void addCookie(
            final HttpServletResponse response, final String name,
            final String value, final String path,
            final Duration maxAge, final String sameSite
    ) {
        final ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(name, value)
                .httpOnly(properties.cookieHttpOnly())
                .secure(properties.cookieSecure())
                .path(path)
                .maxAge(maxAge)
                .sameSite(sameSite);
        final String cookieDomain = properties.cookieDomain();
        if (cookieDomain != null && !cookieDomain.isBlank()) builder.domain(cookieDomain);
        response.addHeader(HttpHeaders.SET_COOKIE, builder.build().toString());
    }

    private Duration nonNegative(final Duration duration) {
        return duration.isNegative() ? Duration.ZERO : duration;
    }
}
