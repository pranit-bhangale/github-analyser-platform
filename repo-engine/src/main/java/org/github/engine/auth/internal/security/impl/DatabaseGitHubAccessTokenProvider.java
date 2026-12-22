package org.github.engine.auth.internal.security.impl;

import lombok.RequiredArgsConstructor;
import org.github.engine.auth.api.GitHubAccessTokenProvider;
import org.github.engine.auth.application.repository.UserRepository;
import org.github.engine.auth.entity.User;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DatabaseGitHubAccessTokenProvider implements GitHubAccessTokenProvider {

    private final UserRepository userRepository;
    private final TextEncryptor textEncryptor;

    @Override
    @Transactional(readOnly = true)
    public Optional<String> findAccessToken(final UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return userRepository.findById(userId)
                .filter(User::isEnabled)
                .map(User::getAccessToken)
                .filter(token -> token != null && !token.isBlank())
                .map(textEncryptor::decrypt);
    }
}
