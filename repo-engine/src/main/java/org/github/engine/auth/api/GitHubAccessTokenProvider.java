package org.github.engine.auth.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Server-side port exposing a user's decrypted GitHub OAuth2 access token to trusted backend modules.
 * Must never be serialized to HTTP responses, JWTs, or logs.
 */
public interface GitHubAccessTokenProvider {

    Optional<String> findAccessToken(UUID userId);
}
