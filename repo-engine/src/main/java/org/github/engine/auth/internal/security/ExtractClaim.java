package org.github.engine.auth.internal.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import org.github.engine.auth.internal.utility.KeyLoader;
import org.github.engine.shared.properties.TokenProperties;
import org.jspecify.annotations.NullMarked;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@NullMarked
public class ExtractClaim {

    private final JwtParser jwtParser;

    public ExtractClaim(final KeyLoader.KeyPair keyPair, final TokenProperties tokenProperties) {
        this.jwtParser = Jwts.parser()
                .verifyWith(keyPair.publicKey())
                .requireIssuer(tokenProperties.token().issuer())
                .clockSkewSeconds(30)
                .build();
    }

    public Claims validateAndParseToken(final String token) {
        if (token.isBlank()) throw new MalformedJwtException("JWT token must not be blank.");
        return jwtParser.parseSignedClaims(token).getPayload();
    }

    public boolean isAccessToken(final Claims claims) {
        return JwtTokenService.TOKEN_TYPE_ACCESS.equals(claims.get(JwtTokenService.CLAIM_TOKEN_TYPE, String.class));
    }

    public boolean isRefreshToken(final Claims claims) {
        return JwtTokenService.TOKEN_TYPE_REFRESH.equals(claims.get(JwtTokenService.CLAIM_TOKEN_TYPE, String.class));
    }

    public UUID getUserId(final Claims claims) {
        return parseUuid(claims.getSubject(), "sub");
    }

    private UUID parseUuid(final String value, final String claimName) {
        if (value.isBlank()) throw new MalformedJwtException("Missing JWT claim: " + claimName);
        try {
            return UUID.fromString(value);
        } catch (final IllegalArgumentException ex) {
            throw new MalformedJwtException("Invalid UUID in JWT claim: " + claimName, ex);
        }
    }

    public UUID getTokenId(final Claims claims) {
        return parseUuid(claims.getId(), "jti");
    }
}
