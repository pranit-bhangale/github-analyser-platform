package org.github.engine.auth.model;

import lombok.Builder;
import org.github.engine.auth.api.CurrentUser;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

@Builder
public record AuthUserResponse(
        UUID id,
        Long githubId,
        String githubUsername,
        String displayName,
        @Nullable String avatarUrl,
        String role
) {
    public static AuthUserResponse from(final CurrentUser user) {
        return AuthUserResponse.builder()
                .id(user.id())
                .githubId(user.githubId())
                .githubUsername(user.githubUsername())
                .displayName(user.displayName())
                .avatarUrl(user.avatarUrl())
                .role(user.role())
                .build();
    }
}
