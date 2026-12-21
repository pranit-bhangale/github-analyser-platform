package org.github.engine.auth.internal.security.impl;

import org.github.engine.auth.internal.security.CookieService;
import org.github.engine.auth.model.TokenPair;
import org.github.engine.shared.properties.CookieProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CookieServiceImplTest {

    @Test
    void scopesRefreshCookieToAuthPathAndSetsSecurityAttributes() {
        final CookieProperties properties = new CookieProperties(
                new CookieProperties.Name("refresh_token", "access_token", "oauth2_auth_request"),
                true,
                true,
                "",
                "Lax"
        );
        final CookieService cookieService = new CookieServiceImpl(properties);
        final MockHttpServletResponse response = new MockHttpServletResponse();
        final Instant now = Instant.now();
        final TokenPair pair = new TokenPair(
                "access.jwt",
                now.plus(Duration.ofMinutes(15)),
                "refresh.jwt",
                UUID.randomUUID(),
                now.plus(Duration.ofDays(14))
        );

        cookieService.attachTokenPair(response, pair);

        final List<String> setCookies = response.getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(setCookies).hasSize(2);
        assertThat(setCookies.get(0))
                .contains("access_token=access.jwt")
                .contains("Path=/;")
                .contains("HttpOnly")
                .contains("Secure")
                .contains("SameSite=Lax");
        assertThat(setCookies.get(1))
                .contains("refresh_token=refresh.jwt")
                .contains("Path=/api/v1/auth")
                .contains("HttpOnly")
                .contains("Secure")
                .contains("SameSite=Lax");
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
    }
}
