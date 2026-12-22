package org.github.engine.source.internal.sync;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Paces live repository SSE emissions (default 1s) so UI cards stream in cleanly and visibly.
 */
@Component
@RequiredArgsConstructor
class RepoSyncPacer {

    private final RepoSyncProperties properties;

    void pauseBetweenItems() {
        final Duration delay = properties.streamEmitDelay();
        if (delay == null || delay.isZero() || delay.isNegative()) return;
        try {
            Thread.sleep(delay.toMillis());
        } catch (final InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while pacing repository stream.", ex);
        }
    }
}
