package org.github.engine.client.api;

import lombok.Getter;

import java.time.Instant;

/**
 * Exception raised when a call to the GitHub API fails (auth failure, rate limit, GraphQL error, etc.).
 */
public class GitHubApiException extends RuntimeException {

    private final int statusCode;
    @Getter
    private final boolean rateLimited;
    private final Instant rateLimitResetAt;

    public GitHubApiException(String message, int statusCode, boolean rateLimited, Instant rateLimitResetAt) {
        super(message);
        this.statusCode = statusCode;
        this.rateLimited = rateLimited;
        this.rateLimitResetAt = rateLimitResetAt;
    }

    public GitHubApiException(String message, int statusCode, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.rateLimited = false;
        this.rateLimitResetAt = null;
    }

    public int statusCode() {
        return statusCode;
    }

    public boolean isUnauthorized() {
        return statusCode == 401;
    }

    public Instant rateLimitResetAt() {
        return rateLimitResetAt;
    }
}
