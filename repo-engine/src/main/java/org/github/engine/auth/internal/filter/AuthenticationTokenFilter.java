package org.github.engine.auth.internal.filter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.application.service.UserDetailService;
import org.github.engine.auth.internal.endpoints.PublicEndpointRegistry;
import org.github.engine.auth.internal.security.ExtractClaim;
import org.github.engine.auth.internal.security.TokenResolver;
import org.github.engine.auth.internal.utility.SecurityResponse;
import org.github.engine.auth.model.UserDetail;
import org.jspecify.annotations.NullMarked;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
@NullMarked
public class AuthenticationTokenFilter extends OncePerRequestFilter {

    private final ExtractClaim extractClaim;
    private final PublicEndpointRegistry publicEndpointRegistry;
    private final TokenResolver tokenResolver;
    private final UserDetailService userDetailService;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    @Override
    protected boolean shouldNotFilter(final HttpServletRequest request) {
        final String path = resolveApplicationPath(request);
        return Arrays.stream(publicEndpointRegistry.patterns())
                .anyMatch(pattern -> pathMatcher.match(pattern, path));
    }

    @Override
    protected void doFilterInternal(
            final HttpServletRequest request, final HttpServletResponse response, final FilterChain filterChain
    ) throws ServletException, IOException {
        log.trace("Authenticating request: {} {}", request.getMethod(), request.getRequestURI());
        try {
            final String accessToken = tokenResolver.resolveAccessToken(request);
            if (accessToken == null) {
                filterChain.doFilter(request, response);
                return;
            }
            final Claims claims = extractClaim.validateAndParseToken(accessToken);
            if (!extractClaim.isAccessToken(claims)) {
                SecurityContextHolder.clearContext();
                log.warn("Rejected non-access JWT used on protected endpoint: {}", request.getRequestURI());
                SecurityResponse.unauthorized(request, response, "Invalid access token type.");
                return;
            }
            final UUID userId = extractClaim.getUserId(claims);
            final UserDetail details = userDetailService.loadUserById(userId);
            if (!isUserEligibleForAuthentication(details)) {
                SecurityContextHolder.clearContext();
                log.warn("Rejected disabled or locked user account. userId: {}", userId);
                SecurityResponse.unauthorized(request, response, "User account is not active.");
                return;
            }
            authenticate(request, details);
            log.trace("Authenticated user. userId: {}", userId);
        } catch (final UsernameNotFoundException ex) {
            SecurityContextHolder.clearContext();
            log.warn("Authentication token references unknown user.");
            SecurityResponse.unauthorized(request, response, "Invalid authentication token.");
            return;
        } catch (final JwtException ex) {
            SecurityContextHolder.clearContext();
            log.debug("Rejected invalid or expired access token: {}", ex.getMessage());
            SecurityResponse.unauthorized(request, response, "Invalid or expired access token.");
            return;
        } catch (final Exception ex) {
            SecurityContextHolder.clearContext();
            log.error("Unexpected authentication error for {}", request.getRequestURI(), ex);
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Authentication failed.");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean isUserEligibleForAuthentication(final UserDetails userDetails) {
        return userDetails.isEnabled()
                && userDetails.isAccountNonExpired()
                && userDetails.isAccountNonLocked()
                && userDetails.isCredentialsNonExpired();
    }

    private void authenticate(final HttpServletRequest request, final UserDetails details) {
        final UsernamePasswordAuthenticationToken authentication = UsernamePasswordAuthenticationToken.authenticated(
                details, null, details.getAuthorities()
        );
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private String resolveApplicationPath(final HttpServletRequest request) {
        final String contextPath = request.getContextPath();
        final String requestUri = request.getRequestURI();
        if (contextPath != null && !contextPath.isEmpty() && requestUri.startsWith(contextPath)) {
            return requestUri.substring(contextPath.length());
        }
        return requestUri;
    }
}
