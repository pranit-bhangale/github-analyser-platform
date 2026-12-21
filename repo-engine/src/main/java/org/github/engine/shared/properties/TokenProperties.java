package org.github.engine.shared.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Builder
@Validated
@ConfigurationProperties(prefix = "security")
public record TokenProperties(
        @Valid @NotNull AccessToken accessToken,
        @Valid @NotNull RefreshToken refreshToken,
        @Valid @NotNull Token token
) {
    @Builder
    public record AccessToken(@NotNull Duration expiration) {
    }

    @Builder
    public record RefreshToken(@NotNull Duration expiration) {
    }

    @Builder
    public record Token(@NotBlank String issuer) {
    }
}
