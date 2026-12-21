package org.github.engine.auth.internal.oauth2;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.entity.User;
import org.github.engine.auth.model.GithubUserInfo;
import org.github.engine.auth.model.UserDetail;
import org.jspecify.annotations.NullMarked;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class GithubOAuth2UserService extends DefaultOAuth2UserService {

    private final GitHubUserInfoExtractor userInfoExtractor;
    private final GithubOAuth2UserProvisioningService provisioningService;

    @Override
    public @NullMarked OAuth2User loadUser(final OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        final OAuth2User githubUser = super.loadUser(userRequest);
        final String accessToken = userRequest.getAccessToken().getTokenValue();
        final String tokenScopes = userRequest.getAccessToken()
                .getScopes()
                .stream()
                .sorted()
                .collect(Collectors.joining(","));

        final GithubUserInfo userInfo = userInfoExtractor.extractUserInfo(githubUser, accessToken, tokenScopes);
        final User user = provisioningService.provisionUser(userInfo);
        if (!user.isEnabled()) {
            throw new OAuth2AuthenticationException(new OAuth2Error("account_disabled"), "User account is disabled.");
        }

        log.info("GitHub OAuth2 authentication successful. userId: {}", user.getId());
        final Set<GrantedAuthority> authorities = Set.of(user.getDomainRole().toGrantedAuthority());
        return UserDetail.builder()
                .id(user.getId())
                .githubId(user.getGithubId())
                .githubUsername(user.getGithubUsername())
                .displayName(user.getDisplayName())
                .avatarUrl(user.getAvatarUrl())
                .enabled(user.isEnabled())
                .authorities(authorities)
                .attributes(githubUser.getAttributes())
                .build();
    }
}
