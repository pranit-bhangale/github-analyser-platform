package org.github.engine.auth.internal.endpoints;

import org.github.engine.shared.security.PublicEndpointProvider;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * Aggregates public endpoints contributed by all application modules.
 */
@Component
public class PublicEndpointRegistry {

    private final String[] publicEndpoints;

    public PublicEndpointRegistry(final List<PublicEndpointProvider> providers) {
        this.publicEndpoints = providers.stream()
                .flatMap(provider -> Arrays.stream(provider.publicEndpoints()))
                .distinct()
                .toArray(String[]::new);
    }

    public String[] patterns() {
        return publicEndpoints.clone();
    }
}
