package com.enterprise.enms.security;

import com.enterprise.enms.database.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Records administrative and security audit trail entries (UTC timestamps, no plaintext secrets).
 * Maintains an in-memory buffer for the UI and optionally persists entries to MySQL {@code audit_logs}.
 */
public class AuditService {

    private static final String INSERT_AUDIT_SQL =
            "INSERT INTO audit_logs (username, action, entity_type, entity_id, timestamp, details) VALUES (?, ?, ?, ?, ?, ?)";

    private final List<AuditEntry> entries = new ArrayList<>();
    private final DatabaseConnection databaseConnection;

    public AuditService() {
        this(null);
    }

    public AuditService(DatabaseConnection databaseConnection) {
        this.databaseConnection = databaseConnection;
    }

    public void record(UserSession session, String action, String entityType, String details) {
        String user = session != null ? session.username() : "anonymous";
        Role role = session != null ? session.role() : null;
        record(user, role, action, entityType, details);
    }

    public synchronized void record(String username, Role role, String action, String entityType, String details) {
        Instant now = Instant.now();
        String safeUser = (username == null || username.isBlank()) ? "unknown" : username.trim();
        String safeAction = (action == null || action.isBlank()) ? "UNKNOWN" : action.trim();
        String safeEntity = (entityType == null || entityType.isBlank()) ? "SYSTEM" : entityType.trim();
        String safeDetails = details != null ? details : "";

        entries.add(new AuditEntry(
                now,
                safeUser,
                role != null ? role.getDisplayName() : "Unknown",
                safeAction,
                safeEntity,
                safeDetails
        ));
        persistIfAvailable(now, safeUser, safeAction, safeEntity, safeDetails);
    }

    public synchronized List<AuditEntry> getEntries() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    private void persistIfAvailable(Instant timestamp, String username, String action, String entityType, String details) {
        if (databaseConnection == null) {
            return;
        }
        try (Connection conn = databaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(INSERT_AUDIT_SQL)) {
            ps.setString(1, username);
            ps.setString(2, action);
            ps.setString(3, entityType);
            ps.setString(4, null);
            ps.setTimestamp(5, Timestamp.from(timestamp));
            ps.setString(6, details);
            ps.executeUpdate();
        } catch (SQLException ignored) {
            // Do not block application operations if the DB is offline or schema is not yet initialized.
        }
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
