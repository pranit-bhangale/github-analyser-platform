package org.github.engine.shared.properties;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Builder
@Validated
@ConfigurationProperties(prefix = "oauth2")
public record Oauth2UrlProperties(
        @NotBlank String success,
        @NotBlank String failure
) {
}
