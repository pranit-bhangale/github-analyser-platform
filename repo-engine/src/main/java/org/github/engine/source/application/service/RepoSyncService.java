package org.github.engine.source.application.service;

import io.spring.streamsource.Source;
import org.github.engine.source.model.RepoStreamEvent;
import org.github.engine.source.model.RepoSyncStatusResponse;

import java.util.UUID;

/**
 * Facade for triggering per-user repository syncs, inspecting sync state, and opening SSE streams.
 */
public interface RepoSyncService {

    RepoSyncStatusResponse status(UUID userId);

    RepoSyncStatusResponse triggerAsyncSync(UUID userId, String trigger);

    Source<RepoStreamEvent> openStream(UUID userId, boolean forceRefresh);
}
