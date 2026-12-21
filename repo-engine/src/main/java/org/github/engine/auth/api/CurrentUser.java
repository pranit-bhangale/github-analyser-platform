package org.github.engine.auth.api;

import lombok.Builder;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Public read-only representation of the authenticated user exposed to other modules.
 * Never exposes GitHub access tokens or refresh token hashes.
 */
@Builder
public record CurrentUser(
        UUID id,
        Long githubId,
        String githubUsername,
        String displayName,
        @Nullable String avatarUrl,
        String role
) {
}
