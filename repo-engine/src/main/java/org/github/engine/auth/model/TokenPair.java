package org.github.engine.auth.model;

import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

/**
 * Issued access + refresh JWT pair with metadata for cookie attachment and persistence.
 */
@Builder
public record TokenPair(
        String accessToken,
        Instant accessTokenExpiresAt,
        String refreshToken,
        UUID refreshTokenId,
        Instant refreshTokenExpiresAt
) {
}
