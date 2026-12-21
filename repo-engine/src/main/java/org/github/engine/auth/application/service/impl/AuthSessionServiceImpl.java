package org.github.engine.auth.application.service.impl;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.application.repository.RefreshTokenRepository;
import org.github.engine.auth.application.repository.UserRepository;
import org.github.engine.auth.application.service.AuthSessionService;
import org.github.engine.auth.entity.RefreshToken;
import org.github.engine.auth.entity.User;
import org.github.engine.auth.exception.InvalidRefreshTokenException;
import org.github.engine.auth.internal.security.ExtractClaim;
import org.github.engine.auth.internal.security.JwtTokenService;
import org.github.engine.auth.internal.utility.TokenHasher;
import org.github.engine.auth.model.TokenPair;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthSessionServiceImpl implements AuthSessionService {

    private static final int MAX_USER_AGENT_LENGTH = 512;
    private static final int MAX_IP_LENGTH = 64;

    private final JwtTokenService jwtTokenService;
    private final ExtractClaim extractClaim;
    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public TokenPair issueNewSession(
            final UUID userId, final @Nullable String userAgent, final @Nullable String ipAddress
    ) {
        final User user = userRepository.findById(userId)
                .orElseThrow(() -> new InvalidRefreshTokenException("User account not found."));
        if (!user.isEnabled()) throw new InvalidRefreshTokenException("User account is disabled.");
        final TokenPair tokenPair = jwtTokenService.generateTokenPair(user);
        persistRefreshToken(user, tokenPair, userAgent, ipAddress);
        log.debug("Issued new token session. userId: {}", user.getId());
        return tokenPair;
    }

    /**
     * Rotates a refresh token atomically with row-level locking and reuse detection.
     * Uses {@code REQUIRES_NEW} + {@code noRollbackFor} so security revocations always commit
     * independently even when throwing {@link InvalidRefreshTokenException} or called inside another transaction.
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = InvalidRefreshTokenException.class)
    public TokenPair refreshSession(
            final @Nullable String rawRefreshToken, final @Nullable String userAgent, final @Nullable String ipAddress
    ) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new InvalidRefreshTokenException("Refresh token is missing.");
        }
        final Claims claims = parseAndValidateRefreshClaims(rawRefreshToken);
        final UUID tokenId = extractClaim.getTokenId(claims);
        final UUID userId = extractClaim.getUserId(claims);
        final String tokenHash = TokenHasher.sha256Hex(rawRefreshToken);
        final Instant now = Instant.now();
        final RefreshToken stored = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> {
                    log.warn("Unrecognized refresh token presented. userId: {}", userId);
                    return new InvalidRefreshTokenException("Invalid or expired refresh token.");
                });
        if (stored.isRevoked()) {
            log.warn("Refresh token reuse detected! Revoking all active tokens for userId: {}", stored.getUser().getId());
            refreshTokenRepository.revokeAllActiveByUserId(stored.getUser().getId(), now);
            throw new InvalidRefreshTokenException("Invalid or expired refresh token.");
        }
        if (!stored.getId().equals(tokenId) || !stored.getUser().getId().equals(userId)) {
            log.warn("Refresh token claim mismatch detected. Revoking all active tokens for userId: {}", stored.getUser().getId());
            refreshTokenRepository.revokeAllActiveByUserId(stored.getUser().getId(), now);
            throw new InvalidRefreshTokenException("Invalid or expired refresh token.");
        }
        if (stored.isExpired(now)) {
            stored.revoke(now);
            throw new InvalidRefreshTokenException("Invalid or expired refresh token.");
        }
        final User user = stored.getUser();
        if (!user.isEnabled()) {
            log.warn("Disabled user attempted refresh. Revoking all active tokens for userId: {}", user.getId());
            refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now);
            throw new InvalidRefreshTokenException("User account is disabled.");
        }
        final TokenPair newTokenPair = jwtTokenService.generateTokenPair(user);
        persistRefreshToken(user, newTokenPair, userAgent, ipAddress);
        stored.rotateTo(newTokenPair.refreshTokenId(), now);
        log.debug("Rotated refresh token successfully. userId: {}", user.getId());
        return newTokenPair;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void logout(final @Nullable String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) return;
        final String tokenHash = TokenHasher.sha256Hex(rawRefreshToken);
        refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .ifPresent(stored -> {
                    stored.revoke(Instant.now());
                    log.debug("Revoked refresh token on logout. tokenId: {}", stored.getId());
                });
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void logoutAll(final UUID userId) {
        final int revoked = refreshTokenRepository.revokeAllActiveByUserId(userId, Instant.now());
        log.info("Revoked {} active refresh tokens for userId: {}", revoked, userId);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int purgeExpiredOrRevokedBefore(final Instant cutoff) {
        return refreshTokenRepository.deleteExpiredOrRevokedBefore(cutoff);
    }

    private Claims parseAndValidateRefreshClaims(final String rawRefreshToken) {
        try {
            final Claims claims = extractClaim.validateAndParseToken(rawRefreshToken);
            if (!extractClaim.isRefreshToken(claims)) {
                throw new InvalidRefreshTokenException("Invalid or expired refresh token.");
            }
            return claims;
        } catch (final JwtException ex) {
            throw new InvalidRefreshTokenException("Invalid or expired refresh token.", ex);
        }
    }

    private void persistRefreshToken(
            final User user, final TokenPair tokenPair, final @Nullable String userAgent, final @Nullable String ipAddress
    ) {
        final RefreshToken entity = RefreshToken.builder()
                .id(tokenPair.refreshTokenId())
                .user(user)
                .tokenHash(TokenHasher.sha256Hex(tokenPair.refreshToken()))
                .expiresAt(tokenPair.refreshTokenExpiresAt())
                .userAgent(truncate(userAgent, MAX_USER_AGENT_LENGTH))
                .ipAddress(truncate(ipAddress, MAX_IP_LENGTH))
                .build();
        refreshTokenRepository.save(entity);
    }

    private @Nullable String truncate(final @Nullable String value, final int maxLength) {
        if (value == null || value.isBlank()) return null;
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
