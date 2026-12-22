package org.github.engine.auth.api;

import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain event published when a user completes GitHub OAuth2 login.
 * Never carries access tokens; downstream modules resolve tokens via {@link GitHubAccessTokenProvider}.
 */
@Builder
public record UserAuthenticatedEvent(
        UUID userId,
        Long githubId,
        String githubUsername,
        Instant occurredAt
) {
}
