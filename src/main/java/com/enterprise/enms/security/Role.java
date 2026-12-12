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
}
