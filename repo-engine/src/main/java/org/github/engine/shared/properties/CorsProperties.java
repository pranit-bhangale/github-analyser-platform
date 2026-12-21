package org.github.engine.shared.properties;

import jakarta.validation.constraints.NotEmpty;
import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@Builder
@Validated
@ConfigurationProperties(prefix = "security.cors")
public record CorsProperties(
        @NotEmpty List<String> allowedOrigins,
        @NotEmpty List<String> allowedMethods,
        @NotEmpty List<String> allowedHeaders,
        boolean allowCredentials
) {
}
