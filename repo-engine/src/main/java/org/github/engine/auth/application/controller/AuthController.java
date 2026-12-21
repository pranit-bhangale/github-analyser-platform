package org.github.engine.auth.application.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.api.CurrentUserProvider;
import org.github.engine.auth.application.service.AuthSessionService;
import org.github.engine.auth.exception.InvalidRefreshTokenException;
import org.github.engine.auth.internal.security.CookieService;
import org.github.engine.auth.internal.security.TokenResolver;
import org.github.engine.auth.model.AuthUserResponse;
import org.github.engine.auth.model.TokenPair;
import org.github.engine.auth.model.UserDetail;
import org.github.engine.shared.exception.UnauthorizedException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@Validated
@RequiredArgsConstructor
public class AuthController {

    private final AuthSessionService authSessionService;
    private final CookieService cookieService;
    private final TokenResolver tokenResolver;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/login")
    public ResponseEntity<Void> loginUrl() {
        final String authorizationUrl = "/oauth2/authorization/github";
        log.info("Redirecting to GitHub OAuth2 authorization URL: {}", authorizationUrl);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(authorizationUrl))
                .build();
    }

    @GetMapping("/me")
    public ResponseEntity<AuthUserResponse> me(final HttpServletResponse response) {
        cookieService.addNoStoreHeaders(response);
        return currentUserProvider.getCurrentUser()
                .map(AuthUserResponse::from)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new UnauthorizedException("Authentication is required."));
    }

    @PostMapping("/refresh")
    public ResponseEntity<Void> refresh(
            final HttpServletRequest request, final HttpServletResponse response
    ) {
        cookieService.addNoStoreHeaders(response);
        final String rawRefreshToken = tokenResolver.resolveRefreshToken(request);
        try {
            final TokenPair tokenPair = authSessionService.refreshSession(
                    rawRefreshToken,
                    request.getHeader(HttpHeaders.USER_AGENT),
                    request.getRemoteAddr()
            );
            cookieService.attachTokenPair(response, tokenPair);
            return ResponseEntity.noContent().build();
        } catch (final InvalidRefreshTokenException ex) {
            log.debug("Refresh rejected: {}", ex.getMessage());
            cookieService.clearAuthCookies(response);
            throw ex;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            final HttpServletRequest request, final HttpServletResponse response
    ) {
        cookieService.addNoStoreHeaders(response);
        final String rawRefreshToken = tokenResolver.resolveRefreshToken(request);
        authSessionService.logout(rawRefreshToken);
        cookieService.clearAuthCookies(response);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(
            final @AuthenticationPrincipal UserDetail userDetail, final HttpServletResponse response
    ) {
        cookieService.addNoStoreHeaders(response);
        if (userDetail != null) authSessionService.logoutAll(userDetail.id());
        cookieService.clearAuthCookies(response);
        return ResponseEntity.noContent().build();
    }
}
