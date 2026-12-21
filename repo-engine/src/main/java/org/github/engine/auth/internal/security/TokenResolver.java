package org.github.engine.auth.internal.security;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

public interface TokenResolver {

    @Nullable String resolveAccessToken(HttpServletRequest request);

    @Nullable String resolveRefreshToken(HttpServletRequest request);

    @Nullable String resolveOAuth2AuthRequest(HttpServletRequest request);
}
