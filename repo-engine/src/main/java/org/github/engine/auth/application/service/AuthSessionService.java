package org.github.engine.auth.application.service;

import org.github.engine.auth.model.TokenPair;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

public interface AuthSessionService {

    TokenPair issueNewSession(UUID userId, @Nullable String userAgent, @Nullable String ipAddress);

    TokenPair refreshSession(@Nullable String rawRefreshToken, @Nullable String userAgent, @Nullable String ipAddress);

    void logout(@Nullable String rawRefreshToken);

    void logoutAll(UUID userId);

    int purgeExpiredOrRevokedBefore(Instant cutoff);
}
