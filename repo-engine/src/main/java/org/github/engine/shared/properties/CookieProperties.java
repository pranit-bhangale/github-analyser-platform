package org.github.engine.shared.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Builder
@Validated
@ConfigurationProperties(prefix = "security.cookie")
public record CookieProperties(
        @Valid @NotNull Name name,
        boolean cookieHttpOnly,
        boolean cookieSecure,
        String cookieDomain,
        @NotBlank String cookieSameSite
) {
    @Builder
    public record Name(
            @NotBlank String refreshTokenName,
            @NotBlank String accessTokenName,
            String oauth2AuthRequestName
    ) {
        public Name {
            if (oauth2AuthRequestName == null || oauth2AuthRequestName.isBlank()) {
                oauth2AuthRequestName = "oauth2_auth_request";
            }
        }
    }
}
