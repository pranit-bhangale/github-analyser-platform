package org.github.engine.auth.internal.job;

import org.github.engine.auth.application.service.AuthSessionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenCleanupJobTest {

    @Mock
    private AuthSessionService authSessionService;

    @Test
    void purgesTokensOlderThanConfiguredRetention() {
        final Instant now = Instant.parse("2026-12-21T12:00:00Z");
        final Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);
        final Duration retention = Duration.ofDays(7);
        final RefreshTokenCleanupJob job = new RefreshTokenCleanupJob(authSessionService, retention, fixedClock);
        when(authSessionService.purgeExpiredOrRevokedBefore(now.minus(retention))).thenReturn(12);

        job.purgeStaleRefreshTokens();

        verify(authSessionService).purgeExpiredOrRevokedBefore(Instant.parse("2026-12-14T12:00:00Z"));
    }
}
