package org.github.engine.auth.internal.job;

import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.application.service.AuthSessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Periodically purges expired and revoked refresh tokens from {@code auth.refresh_tokens}
 * after a configurable forensic retention window.
 */
@Slf4j
@Component
@ConditionalOnProperty(
        prefix = "security.refresh-token.cleanup",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class RefreshTokenCleanupJob {

    private final AuthSessionService authSessionService;
    private final Duration retention;
    private final Clock clock;

    @Autowired
    public RefreshTokenCleanupJob(
            final AuthSessionService authSessionService,
            @Value("${security.refresh-token.cleanup.retention:P7D}") final Duration retention
    ) {
        this(authSessionService, retention, Clock.systemUTC());
    }

    RefreshTokenCleanupJob(
            final AuthSessionService authSessionService, final Duration retention, final Clock clock
    ) {
        this.authSessionService = authSessionService;
        this.retention = retention;
        this.clock = clock;
    }

    @Scheduled(cron = "${security.refresh-token.cleanup.cron:0 0 */6 * * *}", zone = "UTC")
    public void purgeStaleRefreshTokens() {
        final Instant cutoff = clock.instant().minus(retention);
        final int deleted = authSessionService.purgeExpiredOrRevokedBefore(cutoff);
        if (deleted > 0) {
            log.info("Purged {} stale refresh token(s) older than {}.", deleted, cutoff);
        } else {
            log.debug("Refresh token cleanup completed; no rows older than {} to purge.", cutoff);
        }
    }
}
