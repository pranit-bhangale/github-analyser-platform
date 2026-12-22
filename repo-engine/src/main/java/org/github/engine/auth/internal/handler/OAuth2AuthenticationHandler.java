package org.github.engine.auth.internal.handler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.api.UserAuthenticatedEvent;
import org.github.engine.auth.application.service.AuthSessionService;
import org.github.engine.auth.internal.security.CookieService;
import org.github.engine.auth.model.TokenPair;
import org.github.engine.auth.model.UserDetail;
import org.github.engine.shared.properties.Oauth2UrlProperties;
import org.jspecify.annotations.NullMarked;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.time.Instant;
import java.util.Set;

/**
 * Handles both OAuth2 login success (issuing HttpOnly JWT cookie pair) and failure
 * (clearing cookies and redirecting with a sanitized, allow-listed error code).
 */
@Slf4j
@Component
@RequiredArgsConstructor
@NullMarked
public class OAuth2AuthenticationHandler implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

    private static final String DEFAULT_ERROR_CODE = "oauth2";
    private static final Set<String> ALLOWED_UI_ERROR_CODES = Set.of(
            "oauth2",
            "access_denied",
            "account_disabled"
    );

    private final AuthSessionService authSessionService;
    private final CookieService cookieService;
    private final Oauth2UrlProperties oauth2UrlProperties;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public void onAuthenticationSuccess(
            final HttpServletRequest request, final HttpServletResponse response, final Authentication authentication
    ) throws IOException {
        if (!(authentication.getPrincipal() instanceof UserDetail userDetail)) {
            log.error("Unexpected OAuth2 principal type: {}", authentication.getPrincipal() != null
                    ? authentication.getPrincipal().getClass() : "null");
            clearAllAuthState(response);
            redirectFailure(response, DEFAULT_ERROR_CODE);
            return;
        }
        final String userAgent = request.getHeader(HttpHeaders.USER_AGENT);
        final String ipAddress = request.getRemoteAddr();
        final TokenPair tokenPair = authSessionService.issueNewSession(userDetail.id(), userAgent, ipAddress);
        cookieService.attachTokenPair(response, tokenPair);
        eventPublisher.publishEvent(UserAuthenticatedEvent.builder()
                .userId(userDetail.id())
                .githubId(userDetail.githubId())
                .githubUsername(userDetail.githubUsername())
                .occurredAt(Instant.now())
                .build());
        log.info("GitHub OAuth2 login completed and JWT cookies issued. userId: {}", userDetail.id());
        response.sendRedirect(oauth2UrlProperties.success());
    }

    private void clearAllAuthState(final HttpServletResponse response) {
        cookieService.clearOAuth2AuthRequestCookie(response);
        cookieService.clearAuthCookies(response);
    }

    private void redirectFailure(final HttpServletResponse response, final String errorCode) throws IOException {
        final String redirectUrl = UriComponentsBuilder.fromUriString(oauth2UrlProperties.failure())
                .replaceQueryParam("error", errorCode)
                .build()
                .toUriString();
        response.sendRedirect(redirectUrl);
    }

    @Override
    public void onAuthenticationFailure(
            final HttpServletRequest request, final HttpServletResponse response, final AuthenticationException exception
    ) throws IOException {
        final String errorCode = resolveSafeErrorCode(exception);
        log.warn("GitHub OAuth2 login failed [{}]: {}", errorCode, exception.getMessage());
        clearAllAuthState(response);
        redirectFailure(response, errorCode);
    }

    private String resolveSafeErrorCode(final AuthenticationException exception) {
        if (exception instanceof OAuth2AuthenticationException oauth2Ex) {
            final String candidate = oauth2Ex.getError().getErrorCode();
            if (ALLOWED_UI_ERROR_CODES.contains(candidate)) return candidate;
        }
        return DEFAULT_ERROR_CODE;
    }
}
