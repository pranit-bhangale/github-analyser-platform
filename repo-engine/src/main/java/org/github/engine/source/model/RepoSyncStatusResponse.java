package org.github.engine.source.model;

import lombok.Builder;

import java.time.Instant;

@Builder(toBuilder = true)
public record RepoSyncStatusResponse(
        RepoSyncState state,
        int totalExpected,
        int processed,
        int created,
        int updated,
        int unchanged,
        int removed,
        Instant startedAt,
        Instant completedAt,
        Long durationMs,
        String errorMessage
) {
    public static RepoSyncStatusResponse idle() {
        return RepoSyncStatusResponse.builder()
                .state(RepoSyncState.IDLE)
                .build();
    }
}
