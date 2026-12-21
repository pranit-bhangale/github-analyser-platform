package org.github.engine.auth.internal.security;

import org.github.engine.shared.properties.CorsProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OriginValidatorTest {

    private final OriginValidator validator = new OriginValidator(new CorsProperties(
            List.of("http://localhost:3000"),
            List.of("GET", "POST"),
            List.of("Content-Type"),
            true
    ));

    @Test
    void allowsConfiguredOriginAndRejectsForeignOrigin() {
        final MockHttpServletRequest allowed = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");
        allowed.addHeader(HttpHeaders.ORIGIN, "http://localhost:3000");
        assertThat(validator.isAllowed(allowed)).isTrue();

        final MockHttpServletRequest foreign = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");
        foreign.addHeader(HttpHeaders.ORIGIN, "https://evil.example");
        assertThat(validator.isAllowed(foreign)).isFalse();
    }

    @Test
    void checksRefererWhenOriginAbsentAndAllowsMissingBoth() {
        final MockHttpServletRequest goodReferer = new MockHttpServletRequest("POST", "/api/v1/auth/logout");
        goodReferer.addHeader(HttpHeaders.REFERER, "http://localhost:3000/dashboard");
        assertThat(validator.isAllowed(goodReferer)).isTrue();

        final MockHttpServletRequest badReferer = new MockHttpServletRequest("POST", "/api/v1/auth/logout");
        badReferer.addHeader(HttpHeaders.REFERER, "https://evil.example/attack");
        assertThat(validator.isAllowed(badReferer)).isFalse();

        final MockHttpServletRequest noHeaders = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");
        assertThat(validator.isAllowed(noHeaders)).isTrue();
    }
}
