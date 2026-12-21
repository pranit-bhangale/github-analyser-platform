package org.github.engine.auth.internal.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import org.github.engine.auth.application.service.UserDetailService;
import org.github.engine.auth.entity.User;
import org.github.engine.auth.internal.endpoints.AuthPublicEndpointProvider;
import org.github.engine.auth.internal.endpoints.PublicEndpointRegistry;
import org.github.engine.auth.internal.security.ExtractClaim;
import org.github.engine.auth.internal.security.JwtTokenService;
import org.github.engine.auth.internal.security.impl.TokenResolverImpl;
import org.github.engine.auth.internal.utility.KeyLoader;
import org.github.engine.auth.model.Role;
import org.github.engine.auth.model.TokenPair;
import org.github.engine.auth.model.UserDetail;
import org.github.engine.shared.properties.CookieProperties;
import org.github.engine.shared.properties.TokenProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationTokenFilterTest {

    @Mock
    private UserDetailService userDetailService;

    @Mock
    private FilterChain filterChain;

    private JwtTokenService tokenService;
    private AuthenticationTokenFilter filter;
    private User user;
    private UserDetail userDetail;

    @BeforeEach
    void setUp() throws Exception {
        final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        final KeyPair generated = generator.generateKeyPair();
        final KeyLoader.KeyPair keyPair = new KeyLoader.KeyPair(generated.getPrivate(), generated.getPublic());
        final TokenProperties tokenProperties = new TokenProperties(
                new TokenProperties.AccessToken(Duration.ofMinutes(15)),
                new TokenProperties.RefreshToken(Duration.ofDays(14)),
                new TokenProperties.Token("repo-engine")
        );
        final CookieProperties cookieProperties = new CookieProperties(
                new CookieProperties.Name("refresh_token", "access_token", "oauth2_auth_request"),
                true, true, "", "Lax"
        );
        tokenService = new JwtTokenService(keyPair, tokenProperties);
        filter = new AuthenticationTokenFilter(
                new ExtractClaim(keyPair, tokenProperties),
                new PublicEndpointRegistry(List.of(new AuthPublicEndpointProvider())),
                new TokenResolverImpl(cookieProperties),
                userDetailService
        );
        user = User.builder()
                .id(UUID.randomUUID())
                .githubId(100L)
                .githubUsername("dev")
                .displayName("Dev")
                .accessToken("enc")
                .role(Role.USER.name())
                .enabled(true)
                .build();
        userDetail = UserDetail.builder()
                .id(user.getId())
                .githubId(user.getGithubId())
                .githubUsername(user.getGithubUsername())
                .displayName(user.getDisplayName())
                .enabled(true)
                .authorities(Set.of(Role.USER.toGrantedAuthority()))
                .attributes(Map.of())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void passesThroughWhenAccessTokenCookieIsMissing() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/auth/me");
        final MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(response.getStatus()).isEqualTo(200);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void authenticatesValidAccessTokenCookie() throws Exception {
        final TokenPair pair = tokenService.generateTokenPair(user);
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/auth/me");
        request.setCookies(new Cookie("access_token", pair.accessToken()));
        final MockHttpServletResponse response = new MockHttpServletResponse();
        when(userDetailService.loadUserById(user.getId())).thenReturn(userDetail);

        filter.doFilter(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo(userDetail);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void rejectsRefreshTokenPresentedAsAccessToken() throws Exception {
        final TokenPair pair = tokenService.generateTokenPair(user);
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/auth/me");
        request.setCookies(new Cookie("access_token", pair.refreshToken()));
        final MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(filterChain);
    }

    @Test
    void skipsPublicRefreshEndpoint() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");
        final MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(userDetailService);
    }
}
