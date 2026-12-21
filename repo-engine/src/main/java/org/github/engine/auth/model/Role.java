package org.github.engine.auth.model;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Application roles. Currently restricted to {@link #USER} by default for GitHub OAuth2 login.
 */
public enum Role {
    USER;

    private static final String AUTHORITY_PREFIX = "ROLE_";

    public static Role fromNameOrDefault(final String value) {
        if (value == null || value.isBlank()) return USER;
        return Role.valueOf(value.startsWith(AUTHORITY_PREFIX)
                ? value.substring(AUTHORITY_PREFIX.length()) : value);
    }

    public GrantedAuthority toGrantedAuthority() {
        return new SimpleGrantedAuthority(authority());
    }

    public String authority() {
        return AUTHORITY_PREFIX + name();
    }
}
