package org.github.engine.auth.internal.security;

import jakarta.servlet.http.HttpServletResponse;
import org.github.engine.auth.model.TokenPair;

import java.time.Duration;

public interface CookieService {

    String ACCESS_COOKIE_PATH = "/";
    String REFRESH_COOKIE_PATH = "/api/v1/auth";
    String OAUTH2_AUTH_REQUEST_COOKIE_PATH = "/";

    void attachAccessTokenCookie(HttpServletResponse response, String value, Duration maxAge);

    void attachRefreshTokenCookie(HttpServletResponse response, String value, Duration maxAge);

    void attachOAuth2AuthRequestCookie(HttpServletResponse response, String value, Duration maxAge);

    void attachTokenPair(HttpServletResponse response, TokenPair tokenPair);

    void clearAccessTokenCookie(HttpServletResponse response);

    void clearRefreshTokenCookie(HttpServletResponse response);

    void clearOAuth2AuthRequestCookie(HttpServletResponse response);

    void clearAuthCookies(HttpServletResponse response);

    void addNoStoreHeaders(HttpServletResponse response);
}
