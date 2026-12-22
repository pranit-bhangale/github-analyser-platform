package org.github.engine.source.internal.sync;

import io.spring.streamsource.Source;
import org.github.engine.auth.api.GitHubAccessTokenProvider;
import org.github.engine.client.api.GitHubApiClient;
import org.github.engine.client.api.GitHubRateLimiter;
import org.github.engine.client.api.GitHubRepoPage;
import org.github.engine.client.api.GitHubRepoPage.GitHubRepoNode;
import org.github.engine.source.api.RepoSummary;
import org.github.engine.source.entity.RepoMetadata;
import org.github.engine.source.internal.sync.RepoMetadataPersistenceService.PageUpsertResult;
import org.github.engine.source.model.RepoStreamEvent;
import org.github.engine.source.model.RepoSyncState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RepoSyncServiceTest {

    @Mock
    private GitHubAccessTokenProvider tokenProvider;

    @Mock
    private GitHubApiClient gitHubApiClient;

    @Mock
    private GitHubRateLimiter rateLimiter;

    @Mock
    private RepoMetadataPersistenceService persistenceService;

    @Test
    void subscriptionEvictsOldestAndTracksDropsWhenFull() throws Exception {
        final RepoEventSubscription subscription = new RepoEventSubscription(2);
        final RepoStreamEvent e1 = RepoStreamEvent.builder().id("1").name("repo").jsonPayload("{}").build();
        final RepoStreamEvent e2 = RepoStreamEvent.builder().id("2").name("repo").jsonPayload("{}").build();
        final RepoStreamEvent e3 = RepoStreamEvent.builder().id("3").name("repo").jsonPayload("{}").build();

        assertThat(subscription.deliver(e1)).isTrue();
        assertThat(subscription.deliver(e2)).isTrue();
        assertThat(subscription.deliver(e3)).isTrue();

        assertThat(subscription.droppedCount()).isEqualTo(1);
        assertThat(subscription.poll(50).id()).isEqualTo("2");
        assertThat(subscription.poll(50).id()).isEqualTo("3");

        subscription.deliver(e1);
        subscription.deliver(e2);
        subscription.deliverEndSentinel();
        assertThat(subscription.droppedCount()).isEqualTo(2);
        assertThat(subscription.poll(50).id()).isEqualTo("2");
        assertThat(subscription.poll(50).isEndSentinel()).isTrue();
    }

    @Test
    void runnerPacesBetweenEmittedReposAndCompletes() {
        final UUID userId = UUID.randomUUID();
        final Instant now = Instant.parse("2026-12-22T05:00:00Z");

        final GitHubRepoNode n1 = GitHubRepoNode.builder()
                .githubRepoId(1L).owner("octo").name("one").fullName("octo/one")
                .htmlUrl("https://github.com/octo/one").visibility("PUBLIC")
                .defaultBranch("main").headCommitSha("1111111111111111111111111111111111111111")
                .pushedAt(now).updatedAt(now)
                .build();
        final GitHubRepoNode n2 = GitHubRepoNode.builder()
                .githubRepoId(2L).owner("octo").name("two").fullName("octo/two")
                .htmlUrl("https://github.com/octo/two").visibility("PUBLIC")
                .defaultBranch("main").headCommitSha("2222222222222222222222222222222222222222")
                .pushedAt(now).updatedAt(now)
                .build();

        final RepoSummary s1 = RepoSummary.from(RepoMetadata.fromGitHub(userId, n1, now), true);
        final RepoSummary s2 = RepoSummary.from(RepoMetadata.fromGitHub(userId, n2, now), true);

        when(tokenProvider.findAccessToken(userId)).thenReturn(Optional.of("gh-token"));
        when(gitHubApiClient.fetchUserReposPage("gh-token", null, 25))
                .thenReturn(GitHubRepoPage.builder()
                        .repositories(List.of(n1, n2))
                        .hasNextPage(false)
                        .totalCount(2)
                        .build());
        when(persistenceService.upsertPage(eq(userId), eq(List.of(n1, n2)), any(Instant.class)))
                .thenReturn(PageUpsertResult.builder()
                        .changedOrCreated(List.of(s1, s2))
                        .created(2)
                        .build());
        when(persistenceService.removeStaleRepos(eq(userId), anyCollection())).thenReturn(0);

        final RepoSyncPacer pacer = mock(RepoSyncPacer.class);
        final RepoSyncProperties props = RepoSyncProperties.builder()
                .pageSize(25)
                .staleAfter(Duration.ofMinutes(5))
                .maxRepos(100)
                .subscriberQueueCapacity(64)
                .streamEmitDelay(Duration.ofSeconds(1))
                .build();

        final RepoSyncRunner runner = new RepoSyncRunner(
                tokenProvider, gitHubApiClient, rateLimiter, persistenceService,
                new RepoSyncErrorTranslator(), pacer, props
        );
        final RepoSyncStatusTracker tracker = new RepoSyncStatusTracker(64);
        assertThat(tracker.tryStart(now)).isTrue();

        runner.run(userId, tracker);

        assertThat(tracker.currentStatus().state()).isEqualTo(RepoSyncState.COMPLETED);
        assertThat(tracker.currentStatus().created()).isEqualTo(2);
        // Pacing runs strictly between items (once between repo 1 and repo 2).
        verify(pacer, times(1)).pauseBetweenItems();
    }

    @Test
    void serviceStreamsSnapshotAndSummary() throws Exception {
        final UUID userId = UUID.randomUUID();
        final Instant now = Instant.parse("2026-12-22T05:00:00Z");

        final GitHubRepoNode node = GitHubRepoNode.builder()
                .githubRepoId(101L).owner("octo").name("demo").fullName("octo/demo")
                .htmlUrl("https://github.com/octo/demo").visibility("PUBLIC")
                .defaultBranch("main").headCommitSha("abcdef1234567890abcdef1234567890abcdef12")
                .primaryLanguage("Java").stargazersCount(5).forksCount(1).diskUsageKb(128)
                .pushedAt(now).updatedAt(now)
                .build();
        final RepoSummary summary = RepoSummary.from(RepoMetadata.fromGitHub(userId, node, now), true);

        when(tokenProvider.findAccessToken(userId)).thenReturn(Optional.of("gh-token"));
        when(gitHubApiClient.fetchUserReposPage("gh-token", null, 25))
                .thenReturn(GitHubRepoPage.builder()
                        .repositories(List.of(node))
                        .hasNextPage(false)
                        .totalCount(1)
                        .build());
        when(persistenceService.upsertPage(eq(userId), eq(List.of(node)), any(Instant.class)))
                .thenReturn(PageUpsertResult.builder()
                        .changedOrCreated(List.of(summary))
                        .created(1)
                        .build());
        when(persistenceService.removeStaleRepos(eq(userId), anyCollection())).thenReturn(0);
        when(persistenceService.listUserRepositories(userId)).thenReturn(List.of(summary));

        final RepoSyncProperties props = RepoSyncProperties.builder()
                .pageSize(25)
                .staleAfter(Duration.ofMinutes(5))
                .maxRepos(100)
                .subscriberQueueCapacity(64)
                .streamEmitDelay(Duration.ZERO)
                .build();
        final RepoSyncServiceImpl service = new RepoSyncServiceImpl(
                new RepoEventHub(props),
                new RepoSyncRunner(tokenProvider, gitHubApiClient, rateLimiter, persistenceService,
                        new RepoSyncErrorTranslator(), new RepoSyncPacer(props), props),
                new RepoStreamFactory(persistenceService),
                persistenceService,
                props,
                Runnable::run
        );

        final List<RepoStreamEvent> events = new ArrayList<>();
        try (Source<RepoStreamEvent> source = service.openStream(userId, true)) {
            while (source.receiveNext()) {
                events.add(source.next());
            }
        }

        assertThat(events).extracting(RepoStreamEvent::name)
                .containsExactly("sync-status", "repo", "sync-summary");
        assertThat(service.status(userId).state()).isEqualTo(RepoSyncState.COMPLETED);
    }

    @Test
    void repoMetadataApplySnapshotDetectsCommitShaChange() {
        final UUID userId = UUID.randomUUID();
        final Instant t1 = Instant.parse("2026-12-22T05:00:00Z");
        final Instant t2 = t1.plusSeconds(60);

        final GitHubRepoNode initial = GitHubRepoNode.builder()
                .githubRepoId(42L).owner("octo").name("core").fullName("octo/core")
                .htmlUrl("https://github.com/octo/core").visibility("PUBLIC")
                .defaultBranch("main").headCommitSha("1111111111111111111111111111111111111111")
                .primaryLanguage("Java").stargazersCount(1).forksCount(0).diskUsageKb(10)
                .pushedAt(t1).updatedAt(t1)
                .build();
        final RepoMetadata entity = RepoMetadata.fromGitHub(userId, initial, t1);

        assertThat(entity.applySnapshot(initial, t2)).isFalse();

        final GitHubRepoNode updated = GitHubRepoNode.builder()
                .githubRepoId(42L).owner("octo").name("core").fullName("octo/core")
                .htmlUrl("https://github.com/octo/core").visibility("PUBLIC")
                .defaultBranch("main").headCommitSha("2222222222222222222222222222222222222222")
                .primaryLanguage("Java").stargazersCount(1).forksCount(0).diskUsageKb(10)
                .pushedAt(t2).updatedAt(t2)
                .build();
        assertThat(entity.applySnapshot(updated, t2)).isTrue();
        assertThat(entity.getHeadCommitSha()).isEqualTo("2222222222222222222222222222222222222222");
    }
}
