package com.enterprise.enms.security;

import com.enterprise.enms.database.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Authenticates ENMS users against MySQL {@code users}/{@code roles} tables with a PBKDF2-verified
 * local fallback directory when the database is offline.
 */
public class AuthenticationService {

    private static final String AUTH_QUERY = """
            SELECT u.username, u.password_hash, u.account_status, r.role_name
            FROM users u
            JOIN roles r ON u.role_id = r.role_id
            WHERE u.username = ?
            """;

    private final DatabaseConnection databaseConnection;
    private final AuditService auditService;
    private final Map<String, LocalAccount> localAccounts = new ConcurrentHashMap<>();

    public AuthenticationService(DatabaseConnection databaseConnection, AuditService auditService) {
        this.databaseConnection = databaseConnection;
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        seedLocalFallbackAccounts(System.getenv());
    }

    private void seedLocalFallbackAccounts(Map<String, String> env) {
        String adminPwd = envOrDefault(env, "ENMS_ADMIN_PASSWORD", "Admin@123!");
        String engPwd = envOrDefault(env, "ENMS_ENGINEER_PASSWORD", "Engineer@123!");
        String viewerPwd = envOrDefault(env, "ENMS_VIEWER_PASSWORD", "Viewer@123!");

        localAccounts.put("admin", new LocalAccount("admin", PasswordHasher.hash(adminPwd.toCharArray()), Role.ADMINISTRATOR));
        localAccounts.put("engineer", new LocalAccount("engineer", PasswordHasher.hash(engPwd.toCharArray()), Role.NETWORK_ENGINEER));
        localAccounts.put("viewer", new LocalAccount("viewer", PasswordHasher.hash(viewerPwd.toCharArray()), Role.VIEWER));
    }

    private static String envOrDefault(Map<String, String> env, String key, String fallback) {
        if (env != null) {
            String val = env.get(key);
            if (val != null && !val.isBlank()) {
                return val;
            }
        }
        return fallback;
    }

    /**
     * Authenticates a user and returns a {@link UserSession} if valid.
     * Never logs or records the supplied password.
     */
    public Optional<UserSession> authenticate(String username, char[] password) {
        if (username == null || username.isBlank() || password == null || password.length == 0) {
            auditService.record(username, null, "LOGIN_FAILED", "AUTH", "Empty username or password");
            return Optional.empty();
        }
        String normalizedUser = username.trim();
        if (!normalizedUser.matches("^[A-Za-z0-9._-]{2,64}$")) {
            auditService.record(normalizedUser, null, "LOGIN_FAILED", "AUTH", "Invalid username format");
            return Optional.empty();
        }

        Optional<UserSession> dbSession = tryAuthenticateDatabase(normalizedUser, password);
        if (dbSession != null) {
            if (dbSession.isPresent()) {
                UserSession session = dbSession.get();
                auditService.record(session, "LOGIN_SUCCESS", "AUTH", "Authenticated via MySQL directory");
                return dbSession;
            }
            auditService.record(normalizedUser, null, "LOGIN_FAILED", "AUTH", "Invalid credentials (MySQL directory)");
            return Optional.empty();
        }

        LocalAccount local = localAccounts.get(normalizedUser);
        if (local != null && PasswordHasher.verify(password, local.passwordHash())) {
            UserSession session = UserSession.create(local.username(), local.role());
            auditService.record(session, "LOGIN_SUCCESS", "AUTH", "Authenticated via local fallback directory");
            return Optional.of(session);
        }

        auditService.record(normalizedUser, null, "LOGIN_FAILED", "AUTH", "Invalid credentials");
        return Optional.empty();
    }

    public void logout(UserSession session) {
        if (session != null) {
            auditService.record(session, "LOGOUT", "AUTH", "User signed out");
        }
    }

    /**
     * Returns {@code null} if the database is unreachable/uninitialized so the caller can fall back
     * to the local directory; returns {@code Optional.empty()} if the DB answered and rejected login.
     */
    private Optional<UserSession> tryAuthenticateDatabase(String username, char[] password) {
        if (databaseConnection == null) {
            return null;
        }
        try (Connection conn = databaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(AUTH_QUERY)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return hasAnyUsers(conn) ? Optional.empty() : null;
                }
                String status = rs.getString("account_status");
                if (!"Active".equalsIgnoreCase(status)) {
                    return Optional.empty();
                }
                String hash = rs.getString("password_hash");
                Role role = Role.fromString(rs.getString("role_name"));
                if (role != null && PasswordHasher.verify(password, hash)) {
                    return Optional.of(UserSession.create(rs.getString("username"), role));
                }
                return Optional.empty();
            }
        } catch (SQLException ex) {
            return null;
        }
    }

    private static boolean hasAnyUsers(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM users LIMIT 1");
             ResultSet rs = ps.executeQuery()) {
            return rs.next();
        }
    }

    private record LocalAccount(String username, String passwordHash, Role role) {
    }
}
