package org.github.engine.source.internal.sync;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.api.GitHubAccessTokenProvider;
import org.github.engine.client.api.GitHubApiClient;
import org.github.engine.client.api.GitHubApiException;
import org.github.engine.client.api.GitHubRateLimiter;
import org.github.engine.client.api.GitHubRepoPage;
import org.github.engine.source.api.RepoSummary;
import org.github.engine.source.internal.sync.RepoMetadataPersistenceService.PageUpsertResult;
import org.github.engine.source.model.RepoSyncState;
import org.github.engine.source.model.RepoSyncStatusResponse;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Executes a single cursor-paginated GitHub GraphQL sync for one user.
 *
 * <p>Persists each page in batch (skipping unchanged rows) and emits changed/created repositories
 * paced by {@link RepoSyncPacer} (default 1s) so UI cards stream in smoothly.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RepoSyncRunner {

    private final GitHubAccessTokenProvider tokenProvider;
    private final GitHubApiClient gitHubApiClient;
    private final GitHubRateLimiter rateLimiter;
    private final RepoMetadataPersistenceService persistenceService;
    private final RepoSyncErrorTranslator errorTranslator;
    private final RepoSyncPacer pacer;
    private final RepoSyncProperties properties;

    void run(final UUID userId, final RepoSyncStatusTracker tracker) {
        final Instant startedAt = tracker.currentStatus().startedAt() != null ? tracker.currentStatus().startedAt() : Instant.now();
        int totalExpected = 0;
        int processed = 0;
        int created = 0;
        int updated = 0;
        int unchanged = 0;
        int emittedCount = 0;
        try {
            final Optional<String> tokenOpt = tokenProvider.findAccessToken(userId);
            if (tokenOpt.isEmpty()) {
                fail(userId, tracker, startedAt, totalExpected, processed, created, updated, unchanged,
                        "GitHub access token is unavailable. Please sign in again.");
                return;
            }
            final String accessToken = tokenOpt.get();
            final Set<Long> seenGithubRepoIds = new HashSet<>();
            final Instant syncTime = Instant.now();
            String cursor = null;
            int pageIndex = 0;
            while (processed < properties.maxRepos()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new IllegalStateException("Repository sync interrupted.");
                }
                if (pageIndex > 0) rateLimiter.pause();
                final int remaining = properties.maxRepos() - processed;
                final int requestSize = Math.min(properties.pageSize(), remaining);
                final GitHubRepoPage page = gitHubApiClient.fetchUserReposPage(accessToken, cursor, requestSize);
                pageIndex++;
                if (totalExpected == 0) totalExpected = Math.min(page.totalCount(), properties.maxRepos());
                if (page.repositories().isEmpty()) break;
                page.repositories().forEach(node -> seenGithubRepoIds.add(node.githubRepoId()));
                final PageUpsertResult result = persistenceService.upsertPage(userId, page.repositories(), syncTime);
                processed += page.repositories().size();
                created += result.created();
                updated += result.updated();
                unchanged += result.unchanged();
                final int displayTotal = Math.max(totalExpected, processed);
                for (final RepoSummary repo : result.changedOrCreated()) {
                    if (emittedCount > 0) pacer.pauseBetweenItems();
                    tracker.publishRepo(repo);
                    emittedCount++;
                    tracker.updateProgress(RepoSyncStatusResponse.builder()
                            .state(RepoSyncState.RUNNING)
                            .totalExpected(displayTotal)
                            .processed(processed)
                            .created(created)
                            .updated(updated)
                            .unchanged(unchanged)
                            .startedAt(startedAt)
                            .build());
                }
                if (result.changedOrCreated().isEmpty()) {
                    tracker.updateProgress(RepoSyncStatusResponse.builder()
                            .state(RepoSyncState.RUNNING)
                            .totalExpected(displayTotal)
                            .processed(processed)
                            .created(created)
                            .updated(updated)
                            .unchanged(unchanged)
                            .startedAt(startedAt)
                            .build());
                }
                if (!page.hasNextPage() || page.endCursor() == null || page.endCursor().isBlank()) {
                    break;
                }
                cursor = page.endCursor();
            }
            final int removed = persistenceService.removeStaleRepos(userId, seenGithubRepoIds);
            final Instant completedAt = Instant.now();
            final long durationMs = Math.max(0, Duration.between(startedAt, completedAt).toMillis());
            tracker.complete(RepoSyncStatusResponse.builder()
                    .state(RepoSyncState.COMPLETED)
                    .totalExpected(Math.max(totalExpected, processed))
                    .processed(processed)
                    .created(created)
                    .updated(updated)
                    .unchanged(unchanged)
                    .removed(removed)
                    .startedAt(startedAt)
                    .completedAt(completedAt)
                    .durationMs(durationMs)
                    .build());

            log.info("GitHub repository sync completed. userId: {}, processed: {}, created: {}, updated: {}, unchanged: {}, removed: {}, durationMs: {}",
                    userId, processed, created, updated, unchanged, removed, durationMs);
        } catch (final GitHubApiException ex) {
            log.warn("GitHub API error during repository sync. userId: {}, status: {}, rateLimited: {}, message: {}",
                    userId, ex.statusCode(), ex.isRateLimited(), ex.getMessage());
            fail(userId, tracker, startedAt, totalExpected, processed, created, updated, unchanged,
                    errorTranslator.toUserMessage(ex));
        } catch (final Exception ex) {
            log.error("Unexpected failure during repository sync. userId: {}", userId, ex);
            fail(userId, tracker, startedAt, totalExpected, processed, created, updated, unchanged,
                    errorTranslator.toUserMessage(ex));
        }
    }

    private void fail(
            final UUID userId,
            final RepoSyncStatusTracker tracker,
            final Instant startedAt,
            final int totalExpected,
            final int processed,
            final int created,
            final int updated,
            final int unchanged,
            final String safeMessage
    ) {
        final Instant completedAt = Instant.now();
        final long durationMs = Math.max(0, Duration.between(startedAt, completedAt).toMillis());
        tracker.complete(RepoSyncStatusResponse.builder()
                .state(RepoSyncState.FAILED)
                .totalExpected(totalExpected)
                .processed(processed)
                .created(created)
                .updated(updated)
                .unchanged(unchanged)
                .startedAt(startedAt)
                .completedAt(completedAt)
                .durationMs(durationMs)
                .errorMessage(safeMessage)
                .build());
        log.debug("Marked repository sync failed. userId: {}", userId);
    }
}
