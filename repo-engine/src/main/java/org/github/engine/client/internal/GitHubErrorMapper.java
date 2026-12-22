package org.github.engine.client.internal;

import lombok.extern.slf4j.Slf4j;
import org.github.engine.client.api.GitHubApiException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Translates GitHub REST HTTP error responses and GraphQL error payloads into {@link GitHubApiException}.
 */
@Slf4j
final class GitHubErrorMapper {

    private GitHubErrorMapper() {
    }

    static void throwForHttpError(final HttpStatusCode status, final HttpHeaders headers) {
        final int code = status.value();
        final String remaining = headers.getFirst("X-RateLimit-Remaining");
        final String resetHeader = headers.getFirst("X-RateLimit-Reset");
        final String retryAfter = headers.getFirst(HttpHeaders.RETRY_AFTER);
        final boolean rateLimited = code == 429
                || (code == 403 && "0".equals(remaining))
                || (code == 403 && retryAfter != null);
        final Instant resetAt = parseResetInstant(resetHeader, retryAfter);
        final String message = switch (code) {
            case 401 -> "GitHub access token is invalid or expired.";
            case 403 -> rateLimited ? "GitHub API rate limit exceeded." : "GitHub API access forbidden.";
            case 404 -> "GitHub resource not found.";
            case 429 -> "GitHub API rate limit exceeded.";
            default -> "GitHub API request failed with status " + code + ".";
        };
        throw new GitHubApiException(message, code, rateLimited, resetAt);
    }

    private static Instant parseResetInstant(final String resetEpochSeconds, final String retryAfterSeconds) {
        try {
            if (resetEpochSeconds != null && !resetEpochSeconds.isBlank()) {
                return Instant.ofEpochSecond(Long.parseLong(resetEpochSeconds.trim()));
            }
            if (retryAfterSeconds != null && !retryAfterSeconds.isBlank()) {
                return Instant.now().plusSeconds(Long.parseLong(retryAfterSeconds.trim()));
            }
        } catch (final NumberFormatException ignored) {
            // Best-effort header parsing
        }
        return null;
    }

    static void checkGraphQlErrors(final Map<String, Object> response) {
        final Object rawErrors = response.get("errors");
        if (!(rawErrors instanceof List<?> errors) || errors.isEmpty()) return;
        boolean rateLimited = false;
        String firstMessage = "GitHub GraphQL request failed";
        for (final Object err : errors) {
            final Map<String, Object> errMap = asMap(err);
            final String type = asString(errMap.get("type"));
            final String msg = asString(errMap.get("message"));
            if ("RATE_LIMITED".equalsIgnoreCase(type)) rateLimited = true;
            if (msg != null && !msg.isBlank()) {
                firstMessage = msg;
                break;
            }
        }
        if (response.get("data") == null || rateLimited) {
            throw new GitHubApiException(firstMessage, rateLimited ? 429 : 502, rateLimited, null);
        }
        log.debug("GitHub GraphQL returned partial errors: {}", firstMessage);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(final Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private static String asString(final Object value) {
        return value instanceof String s && !s.isBlank() ? s : null;
    }
}
