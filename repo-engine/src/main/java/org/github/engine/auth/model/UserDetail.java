package org.github.engine.auth.model;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Builder
public record UserDetail(
        @NonNull UUID id,
        @NonNull Long githubId,
        @NonNull String githubUsername,
        @NonNull String displayName,
        @Nullable String avatarUrl,
        boolean enabled,
        @NonNull Collection<? extends GrantedAuthority> authorities,
        @NonNull Map<String, Object> attributes
) implements UserDetails, OAuth2User {

    public UserDetail {
        authorities = Set.copyOf(authorities);
        attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }

    @Override
    public @NonNull Map<String, Object> getAttributes() {
        return attributes;
    }

    @Override
    public @NonNull Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public @Nullable String getPassword() {
        return null;
    }

    @Override
    public @NonNull String getUsername() {
        return githubUsername;
    }

    @Override
    public @NonNull String getName() {
        return id.toString();
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
