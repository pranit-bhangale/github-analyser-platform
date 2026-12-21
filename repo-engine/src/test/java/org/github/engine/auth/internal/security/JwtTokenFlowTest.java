package org.github.engine.auth.internal.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.SignatureException;
import org.github.engine.auth.entity.User;
import org.github.engine.auth.internal.utility.KeyLoader;
import org.github.engine.auth.model.Role;
import org.github.engine.auth.model.TokenPair;
import org.github.engine.shared.properties.TokenProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenFlowTest {

    private KeyLoader.KeyPair rsaKeyPair;
    private TokenProperties tokenProperties;
    private JwtTokenService tokenService;
    private ExtractClaim extractClaim;
    private User user;

    @BeforeEach
    void setUp() throws Exception {
        final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        final KeyPair generated = generator.generateKeyPair();
        rsaKeyPair = new KeyLoader.KeyPair(generated.getPrivate(), generated.getPublic());
        tokenProperties = new TokenProperties(
                new TokenProperties.AccessToken(Duration.ofMinutes(15)),
                new TokenProperties.RefreshToken(Duration.ofDays(14)),
                new TokenProperties.Token("repo-engine")
        );
        tokenService = new JwtTokenService(rsaKeyPair, tokenProperties);
        extractClaim = new ExtractClaim(rsaKeyPair, tokenProperties);
        user = User.builder()
                .id(UUID.randomUUID())
                .githubId(123456L)
                .githubUsername("octocat")
                .displayName("The Octocat")
                .accessToken("encrypted")
                .role(Role.USER.name())
                .enabled(true)
                .build();
    }

    @Test
    void generatesAndParsesAccessAndRefreshTokensWithDistinctTypes() {
        final TokenPair pair = tokenService.generateTokenPair(user);

        final Claims accessClaims = extractClaim.validateAndParseToken(pair.accessToken());
        assertThat(extractClaim.isAccessToken(accessClaims)).isTrue();
        assertThat(extractClaim.isRefreshToken(accessClaims)).isFalse();
        assertThat(extractClaim.getUserId(accessClaims)).isEqualTo(user.getId());
        assertThat(accessClaims.get(JwtTokenService.CLAIM_ROLE, String.class)).isEqualTo("USER");
        assertThat(accessClaims.getIssuer()).isEqualTo("repo-engine");

        final Claims refreshClaims = extractClaim.validateAndParseToken(pair.refreshToken());
        assertThat(extractClaim.isRefreshToken(refreshClaims)).isTrue();
        assertThat(extractClaim.isAccessToken(refreshClaims)).isFalse();
        assertThat(extractClaim.getUserId(refreshClaims)).isEqualTo(user.getId());
        assertThat(extractClaim.getTokenId(refreshClaims)).isEqualTo(pair.refreshTokenId());
    }

    @Test
    void rejectsExpiredToken() {
        final Clock pastClock = Clock.fixed(Instant.now().minus(Duration.ofHours(2)), ZoneOffset.UTC);
        final JwtTokenService pastTokenService = new JwtTokenService(rsaKeyPair, tokenProperties, pastClock);
        final TokenPair expiredPair = pastTokenService.generateTokenPair(user);

        assertThatThrownBy(() -> extractClaim.validateAndParseToken(expiredPair.accessToken()))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void rejectsTokenSignedWithDifferentKey() throws Exception {
        final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        final KeyPair other = generator.generateKeyPair();
        final JwtTokenService otherService = new JwtTokenService(
                new KeyLoader.KeyPair(other.getPrivate(), other.getPublic()),
                tokenProperties
        );
        final TokenPair forged = otherService.generateTokenPair(user);

        assertThatThrownBy(() -> extractClaim.validateAndParseToken(forged.accessToken()))
                .isInstanceOf(SignatureException.class);
    }

    @Test
    void rejectsWrongIssuerAndBlankToken() {
        final TokenProperties otherIssuer = new TokenProperties(
                tokenProperties.accessToken(),
                tokenProperties.refreshToken(),
                new TokenProperties.Token("other-issuer")
        );
        final TokenPair pair = new JwtTokenService(rsaKeyPair, otherIssuer).generateTokenPair(user);

        assertThatThrownBy(() -> extractClaim.validateAndParseToken(pair.accessToken()))
                .isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> extractClaim.validateAndParseToken("   "))
                .isInstanceOf(MalformedJwtException.class);
    }
}
