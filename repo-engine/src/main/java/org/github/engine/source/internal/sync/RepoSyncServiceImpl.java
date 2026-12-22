package org.github.engine.source.internal.sync;

import io.spring.streamsource.Source;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.source.application.service.RepoSyncService;
import org.github.engine.source.model.RepoStreamEvent;
import org.github.engine.source.model.RepoSyncState;
import org.github.engine.source.model.RepoSyncStatusResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * Facade implementing {@link RepoSyncService} by coordinating hub, runner, and stream factory.
 */
@Slf4j
@Service
@EnableConfigurationProperties(RepoSyncProperties.class)
public class RepoSyncServiceImpl implements RepoSyncService {

    private final RepoEventHub eventHub;
    private final RepoSyncRunner syncRunner;
    private final RepoStreamFactory streamFactory;
    private final RepoMetadataPersistenceService persistenceService;
    private final RepoSyncProperties properties;
    private final Executor syncExecutor;

    public RepoSyncServiceImpl(
            final RepoEventHub eventHub,
            final RepoSyncRunner syncRunner,
            final RepoStreamFactory streamFactory,
            final RepoMetadataPersistenceService persistenceService,
            final RepoSyncProperties properties,
            @Qualifier("syncExecutor") final Executor syncExecutor
    ) {
        this.eventHub = eventHub;
        this.syncRunner = syncRunner;
        this.streamFactory = streamFactory;
        this.persistenceService = persistenceService;
        this.properties = properties;
        this.syncExecutor = syncExecutor;
    }

    @Override
    public RepoSyncStatusResponse status(final UUID userId) {
        return eventHub.findTracker(userId)
                .map(RepoSyncStatusTracker::currentStatus)
                .orElseGet(RepoSyncStatusResponse::idle);
    }

    @Override
    public RepoSyncStatusResponse triggerAsyncSync(final UUID userId, final String trigger) {
        final RepoSyncStatusTracker tracker = eventHub.trackerFor(userId);
        if (tracker.tryStart(Instant.now())) {
            log.info("Starting GitHub repository sync. userId: {}, trigger: {}", userId, trigger);
            syncExecutor.execute(() -> syncRunner.run(userId, tracker));
        } else {
            log.debug("Skipping duplicate repository sync request (already running). userId: {}, trigger: {}", userId, trigger);
        }
        return tracker.currentStatus();
    }

    @Override
    public Source<RepoStreamEvent> openStream(final UUID userId, final boolean forceRefresh) {
        final RepoSyncStatusTracker tracker = eventHub.trackerFor(userId);
        if (forceRefresh || shouldAutoSync(userId, tracker)) {
            triggerAsyncSync(userId, forceRefresh ? "manual-stream" : "auto-stream");
        }
        return streamFactory.open(userId, tracker);
    }

    private boolean shouldAutoSync(final UUID userId, final RepoSyncStatusTracker tracker) {
        final RepoSyncStatusResponse current = tracker.currentStatus();
        if (current.state() == RepoSyncState.RUNNING) return false;
        if (current.state() == RepoSyncState.COMPLETED && current.completedAt() != null) {
            return Duration.between(current.completedAt(), Instant.now()).compareTo(properties.staleAfter()) >= 0;
        }
        return !persistenceService.hasSyncedRepos(userId);
    }
}
