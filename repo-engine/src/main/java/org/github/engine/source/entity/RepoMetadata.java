package org.github.engine.source.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.github.engine.client.api.GitHubRepoPage.GitHubRepoNode;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "repo_metadata",
        schema = "source",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_repo_metadata_user_github_repo",
                        columnNames = {"user_id", "github_repo_id"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_repo_metadata_user_pushed",
                        columnList = "user_id, pushed_at"
                ),
                @Index(
                        name = "idx_repo_metadata_user_full_name",
                        columnList = "user_id, full_name"
                )
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class RepoMetadata {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "github_repo_id", nullable = false, updatable = false)
    private Long githubRepoId;

    @Column(name = "owner", nullable = false, length = 100)
    private String owner;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "full_name", nullable = false, length = 301)
    private String fullName;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "html_url", nullable = false, length = 500)
    private String htmlUrl;

    @Builder.Default
    @Column(name = "is_private", nullable = false)
    private boolean isPrivate = false;

    @Builder.Default
    @Column(name = "is_fork", nullable = false)
    private boolean isFork = false;

    @Builder.Default
    @Column(name = "is_archived", nullable = false)
    private boolean isArchived = false;

    @Builder.Default
    @Column(name = "visibility", nullable = false, length = 20)
    private String visibility = "PUBLIC";

    @Column(name = "default_branch", length = 255)
    private String defaultBranch;

    @Column(name = "head_commit_sha", length = 40)
    private String headCommitSha;

    @Column(name = "primary_language", length = 100)
    private String primaryLanguage;

    @Builder.Default
    @Column(name = "stargazers_count", nullable = false)
    private int stargazersCount = 0;

    @Builder.Default
    @Column(name = "forks_count", nullable = false)
    private int forksCount = 0;

    @Builder.Default
    @Column(name = "disk_usage_kb", nullable = false)
    private int diskUsageKb = 0;

    @Column(name = "pushed_at")
    private Instant pushedAt;

    @Column(name = "github_updated_at")
    private Instant githubUpdatedAt;

    @Column(name = "last_synced_at", nullable = false)
    private Instant lastSyncedAt;

    @Version
    @Builder.Default
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static RepoMetadata fromGitHub(final UUID userId, final GitHubRepoNode node, final Instant syncTime) {
        return RepoMetadata.builder()
                .userId(userId)
                .githubRepoId(node.githubRepoId())
                .owner(node.owner())
                .name(node.name())
                .fullName(node.fullName())
                .description(node.description())
                .htmlUrl(node.htmlUrl())
                .isPrivate(node.isPrivate())
                .isFork(node.isFork())
                .isArchived(node.isArchived())
                .visibility(node.visibility())
                .defaultBranch(node.defaultBranch())
                .headCommitSha(node.headCommitSha())
                .primaryLanguage(node.primaryLanguage())
                .stargazersCount(node.stargazersCount())
                .forksCount(node.forksCount())
                .diskUsageKb(node.diskUsageKb())
                .pushedAt(node.pushedAt())
                .githubUpdatedAt(node.updatedAt())
                .lastSyncedAt(syncTime)
                .build();
    }

    /**
     * Applies a fresh GitHub snapshot to this entity.
     *
     * @return {@code true} if any user-visible metadata field (including branch or commit SHA) changed
     */
    public boolean applySnapshot(final GitHubRepoNode node, final Instant syncTime) {
        final boolean changed = !Objects.equals(this.owner, node.owner())
                || !Objects.equals(this.name, node.name())
                || !Objects.equals(this.fullName, node.fullName())
                || !Objects.equals(this.description, node.description())
                || !Objects.equals(this.htmlUrl, node.htmlUrl())
                || this.isPrivate != node.isPrivate()
                || this.isFork != node.isFork()
                || this.isArchived != node.isArchived()
                || !Objects.equals(this.visibility, node.visibility())
                || !Objects.equals(this.defaultBranch, node.defaultBranch())
                || !Objects.equals(this.headCommitSha, node.headCommitSha())
                || !Objects.equals(this.primaryLanguage, node.primaryLanguage())
                || this.stargazersCount != node.stargazersCount()
                || this.forksCount != node.forksCount()
                || this.diskUsageKb != node.diskUsageKb()
                || !Objects.equals(this.pushedAt, node.pushedAt())
                || !Objects.equals(this.githubUpdatedAt, node.updatedAt());

        this.lastSyncedAt = syncTime;
        if (!changed) {
            return false;
        }

        this.owner = node.owner();
        this.name = node.name();
        this.fullName = node.fullName();
        this.description = node.description();
        this.htmlUrl = node.htmlUrl();
        this.isPrivate = node.isPrivate();
        this.isFork = node.isFork();
        this.isArchived = node.isArchived();
        this.visibility = node.visibility();
        this.defaultBranch = node.defaultBranch();
        this.headCommitSha = node.headCommitSha();
        this.primaryLanguage = node.primaryLanguage();
        this.stargazersCount = node.stargazersCount();
        this.forksCount = node.forksCount();
        this.diskUsageKb = node.diskUsageKb();
        this.pushedAt = node.pushedAt();
        this.githubUpdatedAt = node.updatedAt();
        return true;
    }

    @PrePersist
    void onCreate() {
        final Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.lastSyncedAt == null) {
            this.lastSyncedAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
