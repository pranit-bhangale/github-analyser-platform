package org.github.engine.auth.application.service.impl;

import lombok.RequiredArgsConstructor;
import org.github.engine.auth.application.repository.UserRepository;
import org.github.engine.auth.application.service.UserDetailService;
import org.github.engine.auth.entity.User;
import org.github.engine.auth.model.UserDetail;
import org.jspecify.annotations.NullMarked;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Loads authenticated users by their immutable internal UUID (JWT {@code sub} claim).
 */
@Service
@RequiredArgsConstructor
@NullMarked
public class UserDetailServiceImpl implements UserDetailService {

    private final UserRepository userRepository;

    @Override
    @Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
    public UserDetails loadUserByUsername(final String username) throws UsernameNotFoundException {
        if (username.isBlank()) throw new UsernameNotFoundException("User identifier must not be blank.");
        try {
            return loadUserById(UUID.fromString(username));
        } catch (final IllegalArgumentException ex) {
            throw new UsernameNotFoundException("Invalid user identifier: " + username, ex);
        }
    }

    @Override
    @Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
    public UserDetail loadUserById(final UUID userId) {
        final User user = userRepository.findById(userId)
                .orElseThrow(() -> new UsernameNotFoundException("User not found for id: " + userId));
        return toUserDetail(user);
    }

    @Override
    public UserDetail toUserDetail(final User user) {
        return UserDetail.builder()
                .id(user.getId())
                .githubId(user.getGithubId())
                .githubUsername(user.getGithubUsername())
                .displayName(user.getDisplayName())
                .avatarUrl(user.getAvatarUrl())
                .enabled(user.isEnabled())
                .authorities(Set.of(user.getDomainRole().toGrantedAuthority()))
                .attributes(Map.of())
                .build();
    }
}
