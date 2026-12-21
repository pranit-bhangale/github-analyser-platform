package org.github.engine.auth.internal.security;

import io.jsonwebtoken.Jwts;
import org.github.engine.auth.entity.User;
import org.github.engine.auth.internal.utility.KeyLoader;
import org.github.engine.auth.model.TokenPair;
import org.github.engine.shared.properties.TokenProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtTokenService {

    public static final String CLAIM_TOKEN_TYPE = "type";
    public static final String CLAIM_ROLE = "role";
    public static final String TOKEN_TYPE_ACCESS = "access";
    public static final String TOKEN_TYPE_REFRESH = "refresh";

    private final KeyLoader.KeyPair keyPair;
    private final TokenProperties tokenProperties;
    private final Clock clock;

    @Autowired
    public JwtTokenService(final KeyLoader.KeyPair keyPair, final TokenProperties tokenProperties) {
        this(keyPair, tokenProperties, Clock.systemUTC());
    }

    JwtTokenService(final KeyLoader.KeyPair keyPair, final TokenProperties tokenProperties, final Clock clock) {
        this.keyPair = keyPair;
        this.tokenProperties = tokenProperties;
        this.clock = clock;
    }

    public TokenPair generateTokenPair(final User user) {
        final Instant now = clock.instant();
        final Instant accessExpiry = now.plus(tokenProperties.accessToken().expiration());
        final Instant refreshExpiry = now.plus(tokenProperties.refreshToken().expiration());
        final UUID refreshTokenId = UUID.randomUUID();
        final String accessToken = generateAccessToken(user, now, accessExpiry);
        final String refreshToken = generateRefreshToken(user.getId(), refreshTokenId, now, refreshExpiry);
        return TokenPair.builder()
                .accessToken(accessToken)
                .accessTokenExpiresAt(accessExpiry)
                .refreshToken(refreshToken)
                .refreshTokenId(refreshTokenId)
                .refreshTokenExpiresAt(refreshExpiry)
                .build();
    }

    private String generateAccessToken(
            final User user, final Instant issuedAt, final Instant expiresAt
    ) {
        return Jwts.builder()
                .header().type("JWT").and()
                .issuer(tokenProperties.token().issuer())
                .subject(user.getId().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .claim(CLAIM_TOKEN_TYPE, TOKEN_TYPE_ACCESS)
                .claim(CLAIM_ROLE, user.getDomainRole().name())
                .signWith(keyPair.privateKey(), Jwts.SIG.RS256)
                .compact();
    }

    private String generateRefreshToken(
            final UUID userId, final UUID refreshTokenId, final Instant issuedAt, final Instant expiresAt
    ) {
        return Jwts.builder()
                .header().type("JWT").and()
                .issuer(tokenProperties.token().issuer())
                .subject(userId.toString())
                .id(refreshTokenId.toString())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .claim(CLAIM_TOKEN_TYPE, TOKEN_TYPE_REFRESH)
                .signWith(keyPair.privateKey(), Jwts.SIG.RS256)
                .compact();
    }
}
