package org.github.engine.source.api;

import lombok.Builder;
import org.github.engine.source.entity.RepoMetadata;

import java.time.Instant;
import java.util.UUID;

/**
 * Public read-only representation of a repository's metadata and default/main branch commit SHA.
 */
@Builder(toBuilder = true)
public record RepoSummary(
        UUID id,
        long githubRepoId,
        String owner,
        String name,
        String fullName,
        String description,
        String htmlUrl,
        boolean isPrivate,
        boolean isFork,
        boolean isArchived,
        String visibility,
        String defaultBranch,
        String headCommitSha,
        String shortCommitSha,
        String primaryLanguage,
        int stargazersCount,
        int forksCount,
        int diskUsageKb,
        Instant pushedAt,
        Instant githubUpdatedAt,
        Instant lastSyncedAt,
        boolean changed
) {
    public static RepoSummary from(final RepoMetadata entity) {
        return from(entity, false);
    }

    public static RepoSummary from(final RepoMetadata entity, final boolean changed) {
        final String sha = entity.getHeadCommitSha();
        final String shortSha = sha != null && sha.length() >= 7 ? sha.substring(0, 7) : sha;
        return RepoSummary.builder()
                .id(entity.getId())
                .githubRepoId(entity.getGithubRepoId())
                .owner(entity.getOwner())
                .name(entity.getName())
                .fullName(entity.getFullName())
                .description(entity.getDescription())
                .htmlUrl(entity.getHtmlUrl())
                .isPrivate(entity.isPrivate())
                .isFork(entity.isFork())
                .isArchived(entity.isArchived())
                .visibility(entity.getVisibility())
                .defaultBranch(entity.getDefaultBranch())
                .headCommitSha(sha)
                .shortCommitSha(shortSha)
                .primaryLanguage(entity.getPrimaryLanguage())
                .stargazersCount(entity.getStargazersCount())
                .forksCount(entity.getForksCount())
                .diskUsageKb(entity.getDiskUsageKb())
                .pushedAt(entity.getPushedAt())
                .githubUpdatedAt(entity.getGithubUpdatedAt())
                .lastSyncedAt(entity.getLastSyncedAt())
                .changed(changed)
                .build();
    }
}
