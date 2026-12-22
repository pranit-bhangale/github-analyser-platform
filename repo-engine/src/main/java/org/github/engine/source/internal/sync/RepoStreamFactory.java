package org.github.engine.source.internal.sync;

import io.spring.streamsource.AbstractSource;
import io.spring.streamsource.Source;
import lombok.RequiredArgsConstructor;
import org.github.engine.source.api.RepoSummary;
import org.github.engine.source.internal.sync.RepoSyncStatusTracker.SubscriptionSnapshot;
import org.github.engine.source.model.RepoStreamEvent;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Factory creating race-free subscribe-then-snapshot {@link Source} streams for SSE delivery.
 */
@Component
@RequiredArgsConstructor
public class RepoStreamFactory {

    private static final long QUEUE_POLL_TIMEOUT_MS = 500;

    private final RepoMetadataPersistenceService persistenceService;

    Source<RepoStreamEvent> open(final UUID userId, final RepoSyncStatusTracker tracker) {
        final SubscriptionSnapshot reg = tracker.subscribeIfRunning();
        final List<RepoSummary> snapshot;
        try {
            snapshot = persistenceService.listUserRepositories(userId);
        } catch (final RuntimeException ex) {
            tracker.unsubscribe(reg.subscription());
            throw ex;
        }

        final Deque<RepoStreamEvent> preface = new ArrayDeque<>(snapshot.size() + 2);
        preface.add(tracker.formatNamed("sync-status", reg.initialStatus()));

        final Set<String> emittedKeys = new HashSet<>(Math.max(16, snapshot.size() * 2));
        for (final RepoSummary repo : snapshot) {
            emittedKeys.add(RepoSyncEventFormatter.dedupKey(repo));
            preface.add(RepoSyncEventFormatter.repoEvent(repo));
        }
        if (!reg.live()) {
            preface.add(tracker.formatNamed("sync-summary", tracker.currentStatus()));
        }

        return new AbstractSource<>() {
            @Override
            protected RepoStreamEvent receiveItem() throws InterruptedException {
                if (!preface.isEmpty()) return preface.pollFirst();
                if (!reg.live() || reg.subscription() == null) return null;
                final RepoEventSubscription subscription = reg.subscription();
                while (true) {
                    final RepoStreamEvent next = subscription.poll(QUEUE_POLL_TIMEOUT_MS);
                    if (next == null) {
                        if (!tracker.isRunning() && subscription.isEmpty()) return null;
                        continue;
                    }
                    if (next.isEndSentinel()) return null;
                    if ("repo".equals(next.name()) && !emittedKeys.add(next.id())) continue;
                    return next;
                }
            }

            @Override
            protected void handleClose(final Throwable failure) {
                tracker.unsubscribe(reg.subscription());
            }
        };
    }
}
