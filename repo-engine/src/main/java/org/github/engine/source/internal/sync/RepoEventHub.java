package org.github.engine.source.internal.sync;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-user registry of {@link RepoSyncStatusTracker} instances (Observer/Pub-Sub hub).
 */
@Component
@RequiredArgsConstructor
public class RepoEventHub {

    private final RepoSyncProperties properties;
    private final ConcurrentHashMap<UUID, RepoSyncStatusTracker> trackers = new ConcurrentHashMap<>();

    RepoSyncStatusTracker trackerFor(final UUID userId) {
        return trackers.computeIfAbsent(userId, ignored -> new RepoSyncStatusTracker(properties.subscriberQueueCapacity()));
    }

    Optional<RepoSyncStatusTracker> findTracker(final UUID userId) {
        return Optional.ofNullable(trackers.get(userId));
    }
}
