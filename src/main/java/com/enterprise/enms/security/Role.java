package com.enterprise.enms.security;

/**
 * RBAC roles defined in ENMS 2.0 Section 8.2.
 */
public enum Role {
    ADMINISTRATOR("Administrator"),
    NETWORK_ENGINEER("Network Engineer"),
    VIEWER("Viewer");

    private final String displayName;

    Role(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static Role fromString(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        for (Role role : values()) {
            if (role.name().equalsIgnoreCase(normalized) || role.displayName.equalsIgnoreCase(normalized)) {
                return role;
            }
        }
        return null;
    }
}
