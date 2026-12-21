package org.github.engine.auth.internal.oauth2;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.application.repository.UserRepository;
import org.github.engine.auth.entity.User;
import org.github.engine.auth.model.GithubUserInfo;
import org.github.engine.auth.model.Role;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class GithubOAuth2UserProvisioningService {

    private final UserRepository userRepository;
    private final TextEncryptor textEncryptor;

    @Transactional(propagation = Propagation.REQUIRED)
    public User provisionUser(final GithubUserInfo userInfo) {
        final String encryptedToken = textEncryptor.encrypt(userInfo.accessToken());
        final Instant now = Instant.now();
        return userRepository.findByGithubId(userInfo.githubId())
                .map(existingUser -> updateExistingUser(existingUser, userInfo, encryptedToken, now))
                .orElseGet(() -> createUser(userInfo, encryptedToken, now));
    }

    private User updateExistingUser(
            final User existingUser,
            final GithubUserInfo userInfo,
            final String encryptedToken,
            final Instant now
    ) {
        existingUser.updateProfile(
                userInfo.githubUsername(),
                userInfo.displayName(),
                userInfo.avatarUrl(),
                encryptedToken,
                userInfo.tokenScopes(),
                now
        );
        log.info("Existing OAuth2 user updated on login. userId: {}", existingUser.getId());
        return userRepository.save(existingUser);
    }

    private User createUser(
            final GithubUserInfo userInfo,
            final String encryptedToken,
            final Instant now
    ) {
        User detail = User.builder()
                .githubId(userInfo.githubId())
                .githubUsername(userInfo.githubUsername())
                .displayName(userInfo.displayName())
                .avatarUrl(userInfo.avatarUrl())
                .accessToken(encryptedToken)
                .tokenScopes(userInfo.tokenScopes())
                .role(Role.USER.name())
                .enabled(true)
                .lastLoginAt(now)
                .build();
        detail = userRepository.save(detail);
        log.info("OAuth2 user provisioned successfully. userId: {}, assignedRole: {}", detail.getId(), detail.getRole());
        return detail;
    }
}
