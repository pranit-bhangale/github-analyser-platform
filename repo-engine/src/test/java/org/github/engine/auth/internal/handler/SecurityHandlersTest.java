package org.github.engine.auth.internal.handler;

import org.github.engine.auth.api.UserAuthenticatedEvent;
import org.github.engine.auth.application.service.AuthSessionService;
import org.github.engine.auth.internal.security.CookieService;
import org.github.engine.auth.model.Role;
import org.github.engine.auth.model.TokenPair;
import org.github.engine.auth.model.UserDetail;
import org.github.engine.shared.properties.Oauth2UrlProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SecurityHandlersTest {

    @Mock
    private AuthSessionService authSessionService;

    @Mock
    private CookieService cookieService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private final Oauth2UrlProperties urlProperties = Oauth2UrlProperties.builder()
            .success("http://localhost:3000/auth/callback")
            .failure("http://localhost:3000/auth/failure")
            .build();

    @Test
    void securityExceptionHandlerWritesUnified401And403Json() throws Exception {
        final SecurityExceptionHandler handler = new SecurityExceptionHandler();
        final MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/auth/me");

        final MockHttpServletResponse unauthorizedResp = new MockHttpServletResponse();
        handler.commence(req, unauthorizedResp, new BadCredentialsException("missing"));
        assertThat(unauthorizedResp.getStatus()).isEqualTo(401);
        assertThat(unauthorizedResp.getContentAsString())
                .contains("\"code\":\"UNAUTHORIZED\"")
                .contains("\"path\":\"/api/v1/auth/me\"");

        final MockHttpServletResponse forbiddenResp = new MockHttpServletResponse();
        handler.handle(req, forbiddenResp, new AccessDeniedException("denied"));
        assertThat(forbiddenResp.getStatus()).isEqualTo(403);
        assertThat(forbiddenResp.getContentAsString())
                .contains("\"code\":\"FORBIDDEN\"")
                .contains("\"path\":\"/api/v1/auth/me\"");
    }

    @Test
    void oauth2HandlerIssuesCookiesOnSuccessAndSanitizesFailureCode() throws Exception {
        final OAuth2AuthenticationHandler handler = new OAuth2AuthenticationHandler(
                authSessionService, cookieService, urlProperties, eventPublisher
        );
        final UUID userId = UUID.randomUUID();
        final UserDetail principal = UserDetail.builder()
                .id(userId)
                .githubId(7L)
                .githubUsername("octo")
                .displayName("Octo")
                .enabled(true)
                .authorities(Set.of(Role.USER.toGrantedAuthority()))
                .attributes(Map.of())
                .build();
        final TokenPair pair = TokenPair.builder()
                .accessToken("a")
                .accessTokenExpiresAt(Instant.now().plus(Duration.ofMinutes(15)))
                .refreshToken("r")
                .refreshTokenId(UUID.randomUUID())
                .refreshTokenExpiresAt(Instant.now().plus(Duration.ofDays(14)))
                .build();
        when(authSessionService.issueNewSession(eq(userId), any(), any())).thenReturn(pair);

        final MockHttpServletResponse successResp = new MockHttpServletResponse();
        handler.onAuthenticationSuccess(
                new MockHttpServletRequest("GET", "/login/oauth2/code/github"),
                successResp,
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.authorities())
        );
        verify(cookieService).attachTokenPair(successResp, pair);
        final ArgumentCaptor<UserAuthenticatedEvent> eventCaptor =
                ArgumentCaptor.forClass(UserAuthenticatedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().userId()).isEqualTo(userId);
        assertThat(eventCaptor.getValue().githubUsername()).isEqualTo("octo");
        assertThat(successResp.getRedirectedUrl()).isEqualTo("http://localhost:3000/auth/callback");

        final MockHttpServletResponse knownFailResp = new MockHttpServletResponse();
        handler.onAuthenticationFailure(
                new MockHttpServletRequest(),
                knownFailResp,
                new OAuth2AuthenticationException(new OAuth2Error("account_disabled"), "disabled")
        );
        verify(cookieService).clearOAuth2AuthRequestCookie(knownFailResp);
        verify(cookieService).clearAuthCookies(knownFailResp);
        assertThat(knownFailResp.getRedirectedUrl())
                .isEqualTo("http://localhost:3000/auth/failure?error=account_disabled");

        final MockHttpServletResponse unknownFailResp = new MockHttpServletResponse();
        handler.onAuthenticationFailure(
                new MockHttpServletRequest(),
                unknownFailResp,
                new OAuth2AuthenticationException(new OAuth2Error("weird_internal_code"), "boom")
        );
        assertThat(unknownFailResp.getRedirectedUrl())
                .isEqualTo("http://localhost:3000/auth/failure?error=oauth2");
    }
}
