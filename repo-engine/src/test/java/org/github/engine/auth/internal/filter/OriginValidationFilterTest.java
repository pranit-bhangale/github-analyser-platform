package org.github.engine.auth.internal.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import org.github.engine.auth.internal.security.OriginValidator;
import org.github.engine.auth.internal.security.impl.TokenResolverImpl;
import org.github.engine.shared.properties.CookieProperties;
import org.github.engine.shared.properties.CorsProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class OriginValidationFilterTest {

    @Mock
    private FilterChain filterChain;

    private final OriginValidationFilter filter = new OriginValidationFilter(
            new OriginValidator(new CorsProperties(
                    List.of("http://localhost:3000"),
                    List.of("GET", "POST", "PUT", "PATCH", "DELETE"),
                    List.of("Content-Type"),
                    true
            )),
            new TokenResolverImpl(new CookieProperties(
                    new CookieProperties.Name("refresh_token", "access_token", "oauth2_auth_request"),
                    true, true, "", "Lax"
            ))
    );

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
    void blocksForeignOriginOnCookieAuthenticatedMutatingRequests(final String method) throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest(method, "/api/v1/repos/123");
        request.setCookies(new Cookie("access_token", "some.jwt"));
        request.addHeader(HttpHeaders.ORIGIN, "https://evil.example");
        final MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(403);
        verifyNoInteractions(filterChain);
    }

    @Test
    void allowsConfiguredOriginOnCookieAuthenticatedPost() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/repos");
        request.setCookies(new Cookie("access_token", "some.jwt"));
        request.addHeader(HttpHeaders.ORIGIN, "http://localhost:3000");
        final MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void blocksForeignOriginOnAuthEndpointEvenWithoutCookies() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");
        request.addHeader(HttpHeaders.ORIGIN, "https://evil.example");
        final MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(403);
        verifyNoInteractions(filterChain);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "HEAD", "OPTIONS"})
    void skipsSafeMethods(final String method) throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest(method, "/api/v1/repos");
        request.setCookies(new Cookie("access_token", "some.jwt"));
        request.addHeader(HttpHeaders.ORIGIN, "https://evil.example");
        final MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void skipsNonCookieNonAuthPostSuchAsWebhooks() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/webhooks/github");
        request.addHeader(HttpHeaders.ORIGIN, "https://github.com");
        final MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }
}
