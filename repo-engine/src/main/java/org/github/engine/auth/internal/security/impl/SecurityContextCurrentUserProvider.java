package org.github.engine.auth.internal.security.impl;

import org.github.engine.auth.api.CurrentUser;
import org.github.engine.auth.api.CurrentUserProvider;
import org.github.engine.auth.model.Role;
import org.github.engine.auth.model.UserDetail;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class SecurityContextCurrentUserProvider implements CurrentUserProvider {

    @Override
    public Optional<CurrentUser> getCurrentUser() {
        final Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !(authentication.getPrincipal() instanceof UserDetail detail)) return Optional.empty();
        final String role = detail.authorities()
                .stream()
                .map(authority -> Role.fromNameOrDefault(authority.getAuthority()).name())
                .findFirst()
                .orElse(Role.USER.name());
        return Optional.of(CurrentUser.builder()
                .id(detail.id())
                .githubId(detail.githubId())
                .githubUsername(detail.githubUsername())
                .displayName(detail.displayName())
                .avatarUrl(detail.avatarUrl())
                .role(role)
                .build()
        );
    }
}
