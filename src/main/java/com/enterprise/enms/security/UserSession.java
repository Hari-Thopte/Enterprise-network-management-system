package com.enterprise.enms.security;

import java.time.Instant;
import java.util.Objects;

/**
 * Represents an authenticated user session in ENMS 2.0.
 */
public record UserSession(
        String username,
        Role role,
        Instant authenticatedAtUtc
) {
    public UserSession {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("username must not be blank");
        }
        Objects.requireNonNull(role, "role must not be null");
        Objects.requireNonNull(authenticatedAtUtc, "authenticatedAtUtc must not be null");
    }

    public static UserSession create(String username, Role role) {
        return new UserSession(username.trim(), role, Instant.now());
    }
}
