package org.github.engine.auth.application.service;

import org.github.engine.auth.application.repository.RefreshTokenRepository;
import org.github.engine.auth.application.repository.UserRepository;
import org.github.engine.auth.application.service.impl.AuthSessionServiceImpl;
import org.github.engine.auth.entity.RefreshToken;
import org.github.engine.auth.entity.User;
import org.github.engine.auth.exception.InvalidRefreshTokenException;
import org.github.engine.auth.internal.security.ExtractClaim;
import org.github.engine.auth.internal.security.JwtTokenService;
import org.github.engine.auth.internal.utility.KeyLoader;
import org.github.engine.auth.internal.utility.TokenHasher;
import org.github.engine.auth.model.Role;
import org.github.engine.auth.model.TokenPair;
import org.github.engine.shared.properties.TokenProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthSessionServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private UserRepository userRepository;

    private JwtTokenService jwtTokenService;
    private AuthSessionService authSessionService;
    private User user;

    @BeforeEach
    void setUp() throws Exception {
        final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        final KeyPair generated = generator.generateKeyPair();
        final KeyLoader.KeyPair keyPair = new KeyLoader.KeyPair(generated.getPrivate(), generated.getPublic());
        final TokenProperties properties = new TokenProperties(
                new TokenProperties.AccessToken(Duration.ofMinutes(15)),
                new TokenProperties.RefreshToken(Duration.ofDays(14)),
                new TokenProperties.Token("repo-engine")
        );
        jwtTokenService = new JwtTokenService(keyPair, properties);
        final ExtractClaim extractClaim = new ExtractClaim(keyPair, properties);
        authSessionService = new AuthSessionServiceImpl(
                jwtTokenService, extractClaim, refreshTokenRepository, userRepository
        );
        user = User.builder()
                .id(UUID.randomUUID())
                .githubId(42L)
                .githubUsername("alice")
                .displayName("Alice")
                .accessToken("encrypted")
                .role(Role.USER.name())
                .enabled(true)
                .build();
    }

    @Test
    void issueNewSessionStoresHashedRefreshTokenNeverRaw() {
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        final TokenPair pair = authSessionService.issueNewSession(user.getId(), "JUnit", "127.0.0.1");

        final ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        final RefreshToken saved = captor.getValue();
        assertThat(saved.getTokenHash()).isEqualTo(TokenHasher.sha256Hex(pair.refreshToken()));
        assertThat(saved.getTokenHash()).isNotEqualTo(pair.refreshToken());
        assertThat(saved.getId()).isEqualTo(pair.refreshTokenId());
    }

    @Test
    void refreshSessionRotatesToken() {
        final TokenPair original = jwtTokenService.generateTokenPair(user);
        final String originalHash = TokenHasher.sha256Hex(original.refreshToken());
        final RefreshToken stored = RefreshToken.builder()
                .id(original.refreshTokenId())
                .user(user)
                .tokenHash(originalHash)
                .expiresAt(original.refreshTokenExpiresAt())
                .build();

        when(refreshTokenRepository.findByTokenHashForUpdate(originalHash)).thenReturn(Optional.of(stored));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        final TokenPair rotated = authSessionService.refreshSession(original.refreshToken(), "JUnit", "127.0.0.1");

        assertThat(rotated.refreshTokenId()).isNotEqualTo(original.refreshTokenId());
        assertThat(stored.isRevoked()).isTrue();
        assertThat(stored.getReplacedById()).isEqualTo(rotated.refreshTokenId());
    }

    @Test
    void refreshSessionDetectsReuseAndRevokesAllActiveTokensForUser() {
        final TokenPair reused = jwtTokenService.generateTokenPair(user);
        final String reusedHash = TokenHasher.sha256Hex(reused.refreshToken());
        final RefreshToken stored = RefreshToken.builder()
                .id(reused.refreshTokenId())
                .user(user)
                .tokenHash(reusedHash)
                .expiresAt(reused.refreshTokenExpiresAt())
                .revokedAt(Instant.now().minusSeconds(60))
                .build();

        when(refreshTokenRepository.findByTokenHashForUpdate(reusedHash)).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> authSessionService.refreshSession(reused.refreshToken(), "Attacker", "10.0.0.1"))
                .isInstanceOf(InvalidRefreshTokenException.class);
        verify(refreshTokenRepository).revokeAllActiveByUserId(eq(user.getId()), any(Instant.class));
    }

    @Test
    void refreshSessionRejectsAccessTokenTypeConfusion() {
        final TokenPair pair = jwtTokenService.generateTokenPair(user);

        assertThatThrownBy(() -> authSessionService.refreshSession(pair.accessToken(), "JUnit", "127.0.0.1"))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void logoutRevokesPresentedRefreshToken() {
        final TokenPair pair = jwtTokenService.generateTokenPair(user);
        final String hash = TokenHasher.sha256Hex(pair.refreshToken());
        final RefreshToken stored = RefreshToken.builder()
                .id(pair.refreshTokenId())
                .user(user)
                .tokenHash(hash)
                .expiresAt(pair.refreshTokenExpiresAt())
                .build();

        when(refreshTokenRepository.findByTokenHashForUpdate(hash)).thenReturn(Optional.of(stored));

        authSessionService.logout(pair.refreshToken());

        assertThat(stored.isRevoked()).isTrue();
    }
}
