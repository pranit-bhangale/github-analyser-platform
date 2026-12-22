package org.github.engine.client.api;

import lombok.Builder;

import java.time.Instant;
import java.util.List;

/**
 * Page of GitHub repositories returned by cursor-paginated GraphQL fetch.
 */
@Builder
public record GitHubRepoPage(
        List<GitHubRepoNode> repositories,
        String endCursor,
        boolean hasNextPage,
        int totalCount
) {
    public GitHubRepoPage {
        repositories = repositories == null ? List.of() : List.copyOf(repositories);
    }

    /**
     * Lightweight repository metadata including its default/main branch HEAD commit SHA.
     */
    @Builder
    public record GitHubRepoNode(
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
            String primaryLanguage,
            int stargazersCount,
            int forksCount,
            int diskUsageKb,
            Instant pushedAt,
            Instant updatedAt
    ) {
    }
}
