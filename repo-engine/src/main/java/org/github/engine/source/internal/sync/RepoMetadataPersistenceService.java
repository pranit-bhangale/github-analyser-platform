package org.github.engine.source.internal.sync;

import lombok.Builder;
import lombok.RequiredArgsConstructor;
import org.github.engine.client.api.GitHubRepoPage.GitHubRepoNode;
import org.github.engine.source.api.RepoMetadataProvider;
import org.github.engine.source.api.RepoSummary;
import org.github.engine.source.application.repository.RepoMetadataRepository;
import org.github.engine.source.entity.RepoMetadata;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RepoMetadataPersistenceService implements RepoMetadataProvider {

    private final RepoMetadataRepository repository;

    @Override
    @Transactional(readOnly = true)
    public List<RepoSummary> listUserRepositories(final UUID userId) {
        return repository.findAllByUserIdOrdered(userId)
                .stream()
                .map(RepoSummary::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean hasSyncedRepos(final UUID userId) {
        return repository.existsByUserId(userId);
    }

    /**
     * Batch-upserts a page of GitHub repositories in one SELECT + minimal INSERT/UPDATEs.
     * Unchanged repositories are skipped to avoid needless DB writes and optimistic version bumps.
     */
    @Transactional
    public PageUpsertResult upsertPage(final UUID userId, final List<GitHubRepoNode> nodes, final Instant syncTime) {
        if (nodes.isEmpty()) {
            return PageUpsertResult.builder()
                    .changedOrCreated(List.of())
                    .build();
        }
        final Set<Long> githubIds = nodes.stream()
                .map(GitHubRepoNode::githubRepoId)
                .collect(Collectors.toSet());
        final Map<Long, RepoMetadata> existingByGithubId = repository
                .findAllByUserIdAndGithubRepoIdIn(userId, githubIds)
                .stream()
                .collect(Collectors.toMap(RepoMetadata::getGithubRepoId, Function.identity()));
        final List<RepoMetadata> toSave = new ArrayList<>();
        int created = 0;
        int updated = 0;
        int unchanged = 0;
        for (final GitHubRepoNode node : nodes) {
            final RepoMetadata existing = existingByGithubId.get(node.githubRepoId());
            if (existing == null) {
                toSave.add(RepoMetadata.fromGitHub(userId, node, syncTime));
                created++;
            } else if (existing.applySnapshot(node, syncTime)) {
                toSave.add(existing);
                updated++;
            } else {
                unchanged++;
            }
        }
        final List<RepoSummary> changedSummaries = toSave.isEmpty()
                ? List.of() : repository.saveAll(toSave).stream()
                .map(entity -> RepoSummary.from(entity, true))
                .toList();
        return PageUpsertResult.builder()
                .changedOrCreated(changedSummaries)
                .created(created)
                .updated(updated)
                .unchanged(unchanged)
                .build();
    }

    @Transactional
    public int removeStaleRepos(final UUID userId, final Collection<Long> retainedGithubRepoIds) {
        if (retainedGithubRepoIds.isEmpty()) return repository.deleteAllByUserId(userId);
        return repository.deleteByUserIdAndGithubRepoIdNotIn(userId, retainedGithubRepoIds);
    }

    @Builder
    public record PageUpsertResult(List<RepoSummary> changedOrCreated, int created, int updated, int unchanged) {
        public PageUpsertResult {
            changedOrCreated = changedOrCreated == null ? List.of() : List.copyOf(changedOrCreated);
        }
    }
}
