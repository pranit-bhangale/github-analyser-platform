package org.github.engine.auth.model;

import lombok.Builder;

@Builder
public record GithubUserInfo(
        Long githubId,
        String githubUsername,
        String displayName,
        String avatarUrl,
        String accessToken,
        String tokenScopes
) {
}