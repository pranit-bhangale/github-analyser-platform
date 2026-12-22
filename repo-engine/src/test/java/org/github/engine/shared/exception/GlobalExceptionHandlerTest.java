package org.github.engine.shared.exception;

import org.github.engine.auth.exception.InvalidRefreshTokenException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsApiExceptionWithStatusAndErrorCode() {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");
        final ResponseEntity<ApiErrorResponse> response = handler.handleApiException(
                new InvalidRefreshTokenException("Invalid or expired refresh token."), request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("INVALID_REFRESH_TOKEN");
        assertThat(response.getBody().path()).isEqualTo("/api/v1/auth/refresh");
        assertThat(response.getBody().timestamp()).isNotNull();
    }

    @Test
    void hidesInternalDetailsOnDataConflictAndRuntimeException() {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/repos");

        final ResponseEntity<ApiErrorResponse> conflict = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("duplicate key value violates unique constraint uk_secret"),
                request
        );
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody().code()).isEqualTo("DATA_CONFLICT");
        assertThat(conflict.getBody().message()).doesNotContain("uk_secret");

        final ResponseEntity<ApiErrorResponse> runtime = handler.handleRuntimeException(
                new NullPointerException("internal detail"),
                request
        );
        assertThat(runtime.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(runtime.getBody().code()).isEqualTo("INTERNAL_SERVER_ERROR");
        assertThat(runtime.getBody().message()).doesNotContain("internal detail");
    }

    @Test
    void preservesStatusAndReasonForResponseStatusException() {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/stream");

        final ResponseEntity<ApiErrorResponse> badRequest = handler.handleResponseStatusException(
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "mode must be buffered or strict"),
                request
        );
        assertThat(badRequest.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badRequest.getBody()).isNotNull();
        assertThat(badRequest.getBody().message()).isEqualTo("mode must be buffered or strict");

        final ResponseEntity<ApiErrorResponse> unavailable = handler.handleResponseStatusException(
                new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Too many streams"),
                request
        );
        assertThat(unavailable.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(unavailable.getBody()).isNotNull();
        assertThat(unavailable.getBody().message()).isEqualTo("Too many streams");
    }
}
