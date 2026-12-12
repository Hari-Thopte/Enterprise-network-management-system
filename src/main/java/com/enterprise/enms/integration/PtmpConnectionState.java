package com.enterprise.enms.integration;

/**
 * Represents the PTMP connection lifecycle states defined in the ENMS specification.
 */
public enum PtmpConnectionState {
    NOT_CONNECTED("Not connected"),
    CONNECTING("Connecting"),
    NEGOTIATING("Negotiating"),
    AUTHENTICATING("Authenticating"),
    ESTABLISHED("Established"),
    FAILED("Failed");

    private final String displayName;

    PtmpConnectionState(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
