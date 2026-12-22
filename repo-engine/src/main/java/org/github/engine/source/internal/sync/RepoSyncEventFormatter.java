package org.github.engine.source.internal.sync;

import org.github.engine.shared.json.JsonSupport;
import org.github.engine.source.api.RepoSummary;
import org.github.engine.source.model.RepoStreamEvent;

/**
 * Formats domain objects into SSE {@link RepoStreamEvent} envelopes with stable deduplication keys.
 */
final class RepoSyncEventFormatter {

    private RepoSyncEventFormatter() {
    }

    static RepoStreamEvent repoEvent(final RepoSummary repo) {
        return RepoStreamEvent.builder()
                .id(dedupKey(repo))
                .name("repo")
                .jsonPayload(JsonSupport.write(repo))
                .build();
    }

    static RepoStreamEvent namedEvent(final String id, final String name, final Object payload) {
        return RepoStreamEvent.builder()
                .id(id)
                .name(name)
                .jsonPayload(JsonSupport.write(payload))
                .build();
    }

    static String dedupKey(final RepoSummary repo) {
        final String sha = repo.headCommitSha() != null ? repo.headCommitSha() : "empty";
        final String branch = repo.defaultBranch() != null ? repo.defaultBranch() : "none";
        final String pushed = repo.pushedAt() != null ? repo.pushedAt().toString() : "none";
        return repo.githubRepoId() + ":" + branch + ":" + sha + ":" + pushed;
    }
}
