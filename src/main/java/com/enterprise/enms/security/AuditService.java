package com.enterprise.enms.security;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Records administrative and security audit trail entries (UTC timestamps, no plaintext secrets).
 */
public class AuditService {

    private final List<AuditEntry> entries = new ArrayList<>();

    public synchronized void record(String username, Role role, String action, String entityType, String details) {
        entries.add(new AuditEntry(
                Instant.now(),
                username,
                role != null ? role.getDisplayName() : "Unknown",
                action,
                entityType,
                details
        ));
    }

    public synchronized List<AuditEntry> getEntries() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    public record AuditEntry(
            Instant timestampUtc,
            String username,
            String role,
            String action,
            String entityType,
            String details
    ) {
    }
}
