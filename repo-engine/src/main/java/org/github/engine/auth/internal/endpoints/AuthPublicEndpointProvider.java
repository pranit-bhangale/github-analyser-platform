package org.github.engine.auth.internal.endpoints;

import org.github.engine.shared.security.PublicEndpointProvider;
import org.springframework.stereotype.Component;

@Component
public class AuthPublicEndpointProvider implements PublicEndpointProvider {

    private static final String[] ENDPOINTS = {
            "/oauth2/**",
            "/login/oauth2/**",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout",
            "/actuator/health",
            "/actuator/health/**",
            "/error"
    };

    @Override
    public String[] publicEndpoints() {
        return ENDPOINTS.clone();
    }
}
