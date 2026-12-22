package org.github.engine.client.internal;

import org.github.engine.client.api.GitHubRepoPage;
import org.github.engine.client.api.GitHubRepoPage.GitHubRepoNode;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Parses GitHub GraphQL {@code viewer.repositories} responses into typed {@link GitHubRepoPage} models.
 */
final class GitHubGraphQlResponseParser {

    private GitHubGraphQlResponseParser() {
    }

    static GitHubRepoPage parseRepoPage(final Map<String, Object> response) {
        final Map<String, Object> data = asMap(response.get("data"));
        final Map<String, Object> viewer = asMap(data.get("viewer"));
        final Map<String, Object> reposConnection = asMap(viewer.get("repositories"));
        if (reposConnection.isEmpty()) {
            return GitHubRepoPage.builder()
                    .repositories(List.of())
                    .hasNextPage(false)
                    .totalCount(0)
                    .build();
        }

        final int totalCount = asInt(reposConnection.get("totalCount"));
        final Map<String, Object> pageInfo = asMap(reposConnection.get("pageInfo"));
        final boolean hasNextPage = Boolean.TRUE.equals(pageInfo.get("hasNextPage"));
        final String endCursor = asString(pageInfo.get("endCursor"));

        final List<GitHubRepoNode> nodes = new ArrayList<>();
        final Object rawNodes = reposConnection.get("nodes");
        if (rawNodes instanceof List<?> list) {
            for (final Object item : list) {
                final Map<String, Object> nodeMap = asMap(item);
                if (nodeMap.isEmpty()) continue;
                final GitHubRepoNode parsed = parseRepoNode(nodeMap);
                if (parsed != null) nodes.add(parsed);
            }
        }
        return GitHubRepoPage.builder()
                .repositories(nodes)
                .endCursor(endCursor)
                .hasNextPage(hasNextPage)
                .totalCount(totalCount)
                .build();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(final Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private static int asInt(final Object value) {
        return value instanceof Number n ? n.intValue() : 0;
    }

    private static String asString(final Object value) {
        return value instanceof String s && !s.isBlank() ? s : null;
    }

    private static GitHubRepoNode parseRepoNode(final Map<String, Object> node) {
        final Long databaseId = asLong(node.get("databaseId"));
        final String name = asString(node.get("name"));
        final String fullName = asString(node.get("nameWithOwner"));
        final Map<String, Object> ownerMap = asMap(node.get("owner"));
        final String owner = asString(ownerMap.get("login"));
        final String url = asString(node.get("url"));
        if (databaseId == null
                || name == null
                || fullName == null
                || owner == null
                || url == null) return null;
        final Map<String, Object> defaultBranchRef = asMap(node.get("defaultBranchRef"));
        final String defaultBranch = asString(defaultBranchRef.get("name"));
        final Map<String, Object> target = asMap(defaultBranchRef.get("target"));
        final String headCommitSha = asString(target.get("oid"));
        final Map<String, Object> languageMap = asMap(node.get("primaryLanguage"));
        final boolean isPrivate = Boolean.TRUE.equals(node.get("isPrivate"));
        final String visibility = asString(node.get("visibility"));
        return GitHubRepoNode.builder()
                .githubRepoId(databaseId)
                .owner(owner)
                .name(name)
                .fullName(fullName)
                .description(asString(node.get("description")))
                .htmlUrl(url)
                .isPrivate(isPrivate)
                .isFork(Boolean.TRUE.equals(node.get("isFork")))
                .isArchived(Boolean.TRUE.equals(node.get("isArchived")))
                .visibility(visibility != null ? visibility : (isPrivate ? "PRIVATE" : "PUBLIC"))
                .defaultBranch(defaultBranch)
                .headCommitSha(headCommitSha)
                .primaryLanguage(asString(languageMap.get("name")))
                .stargazersCount(asInt(node.get("stargazerCount")))
                .forksCount(asInt(node.get("forkCount")))
                .diskUsageKb(asInt(node.get("diskUsage")))
                .pushedAt(parseInstant(asString(node.get("pushedAt"))))
                .updatedAt(parseInstant(asString(node.get("updatedAt"))))
                .build();
    }

    private static Long asLong(final Object value) {
        return value instanceof Number n ? n.longValue() : null;
    }

    private static Instant parseInstant(final String value) {
        if (value == null) return null;
        try {
            return Instant.parse(value);
        } catch (final DateTimeParseException ignored) {
            return null;
        }
    }
}
