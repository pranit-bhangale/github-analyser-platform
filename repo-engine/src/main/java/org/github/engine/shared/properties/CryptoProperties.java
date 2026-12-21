package org.github.engine.shared.properties;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Builder
@Validated
@ConfigurationProperties(prefix = "security.crypto")
public record CryptoProperties(
        @NotBlank String tokenEncryptorPassword,
        @NotBlank String tokenEncryptorSalt
) {
}
