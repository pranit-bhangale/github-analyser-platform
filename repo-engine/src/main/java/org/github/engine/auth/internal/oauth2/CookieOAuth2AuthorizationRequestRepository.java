package org.github.engine.auth.internal.oauth2;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.internal.security.CookieService;
import org.github.engine.auth.internal.security.TokenResolver;
import org.github.engine.shared.json.JsonSupport;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.Set;

/**
 * Stateless, AES-GCM encrypted, JSON-serialized cookie repository for OAuth2 authorization requests.
 * Delegates cookie serialization and reading to {@link CookieService} and {@link TokenResolver}
 * to keep cookie attributes centralized in a single source of truth.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CookieOAuth2AuthorizationRequestRepository
        implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    private static final Duration COOKIE_TTL = Duration.ofMinutes(5);

    private final CookieService cookieService;
    private final TokenResolver tokenResolver;
    private final TextEncryptor textEncryptor;

    @Builder
    private record StoredAuthorizationRequest(
            String authorizationUri,
            String clientId,
            String redirectUri,
            Set<String> scopes,
            String state,
            Map<String, Object> additionalParameters,
            Map<String, Object> attributes
    ) {
        static StoredAuthorizationRequest from(final OAuth2AuthorizationRequest req) {
            return StoredAuthorizationRequest.builder()
                    .authorizationUri(req.getAuthorizationUri())
                    .clientId(req.getClientId())
                    .redirectUri(req.getRedirectUri())
                    .scopes(req.getScopes())
                    .state(req.getState())
                    .additionalParameters(req.getAdditionalParameters())
                    .attributes(req.getAttributes())
                    .build();
        }

        OAuth2AuthorizationRequest toAuthorizationRequest() {
            return OAuth2AuthorizationRequest.authorizationCode()
                    .authorizationUri(authorizationUri)
                    .clientId(clientId)
                    .redirectUri(redirectUri)
                    .scopes(scopes != null ? scopes : Set.of())
                    .state(state)
                    .additionalParameters(additionalParameters != null ? additionalParameters : Map.of())
                    .attributes(attributes != null ? attributes : Map.of())
                    .build();
        }
    }

    @Override
    public @Nullable OAuth2AuthorizationRequest loadAuthorizationRequest(final @NonNull HttpServletRequest request) {
        final String cookieValue = tokenResolver.resolveOAuth2AuthRequest(request);
        if (!StringUtils.hasText(cookieValue)) {
            return null;
        }
        try {
            final String encrypted = new String(Base64.getUrlDecoder().decode(cookieValue), StandardCharsets.UTF_8);
            final String json = textEncryptor.decrypt(encrypted);
            final StoredAuthorizationRequest stored = JsonSupport.read(json, StoredAuthorizationRequest.class);
            return stored.toAuthorizationRequest();
        } catch (final Exception ex) {
            log.warn("Failed to read OAuth2 authorization request cookie: {}", ex.getMessage());
            return null;
        }
    }

    @Override
    public void saveAuthorizationRequest(
            final @Nullable OAuth2AuthorizationRequest authorizationRequest,
            final @NonNull HttpServletRequest request,
            final @NonNull HttpServletResponse response
    ) {
        if (authorizationRequest == null) {
            removeAuthorizationRequestCookies(response);
            return;
        }
        final StoredAuthorizationRequest stored = StoredAuthorizationRequest.from(authorizationRequest);
        final String json = JsonSupport.write(stored);
        final String encrypted = textEncryptor.encrypt(json);
        final String encoded = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(encrypted.getBytes(StandardCharsets.UTF_8));
        cookieService.attachOAuth2AuthRequestCookie(response, encoded, COOKIE_TTL);
    }

    @Override
    public @Nullable OAuth2AuthorizationRequest removeAuthorizationRequest(
            final @NonNull HttpServletRequest request,
            final @NonNull HttpServletResponse response
    ) {
        final OAuth2AuthorizationRequest authRequest = loadAuthorizationRequest(request);
        removeAuthorizationRequestCookies(response);
        return authRequest;
    }

    public void removeAuthorizationRequestCookies(final HttpServletResponse response) {
        cookieService.clearOAuth2AuthRequestCookie(response);
    }
}
