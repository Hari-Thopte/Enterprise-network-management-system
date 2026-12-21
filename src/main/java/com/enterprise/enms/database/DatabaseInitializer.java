package com.enterprise.enms.database;

import com.enterprise.enms.security.PasswordHasher;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Initializes the ENMS relational schema and seeds default department records.
 */
public class DatabaseInitializer {

    private static final List<String> DEFAULT_DEPARTMENTS = List.of(
            "Sales",
            "Human Resources",
            "Finance",
            "Public Relations",
            "IT",
            "Infrastructure",
            "Unassigned"
    );

    private final DatabaseConnection databaseConnection;

    public DatabaseInitializer(DatabaseConnection databaseConnection) {
        this.databaseConnection = Objects.requireNonNull(databaseConnection, "databaseConnection must not be null");
    }

    public void initializeSchema() throws SQLException, IOException {
        String sqlScript = loadSchemaSql();
        String[] statements = sqlScript.split(";");

        try (Connection conn = databaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            for (String raw : statements) {
                String sql = raw.trim();
                if (!sql.isEmpty()) {
                    stmt.execute(sql);
                }
            }
            seedDepartments(conn);
            seedRoles(conn);
            seedDefaultUsers(conn);
        }
    }

    private void seedDefaultUsers(Connection conn) throws SQLException {
        String checkSql = "SELECT user_id FROM users WHERE username = ?";
        String roleIdSql = "SELECT role_id FROM roles WHERE role_name = ?";
        String insertSql = "INSERT INTO users (username, password_hash, email, role_id, account_status) VALUES (?, ?, ?, ?, 'Active')";

        String adminPwd = System.getenv().getOrDefault("ENMS_ADMIN_PASSWORD", "Admin@123!");
        String engPwd = System.getenv().getOrDefault("ENMS_ENGINEER_PASSWORD", "Engineer@123!");
        String viewerPwd = System.getenv().getOrDefault("ENMS_VIEWER_PASSWORD", "Viewer@123!");

        List<String[]> defaults = List.of(
                new String[]{"admin", adminPwd, "admin@enms.local", "Administrator"},
                new String[]{"engineer", engPwd, "engineer@enms.local", "Network Engineer"},
                new String[]{"viewer", viewerPwd, "viewer@enms.local", "Viewer"}
        );

        try (PreparedStatement check = conn.prepareStatement(checkSql);
             PreparedStatement roleLookup = conn.prepareStatement(roleIdSql);
             PreparedStatement insert = conn.prepareStatement(insertSql)) {
            for (String[] user : defaults) {
                check.setString(1, user[0]);
                try (ResultSet rs = check.executeQuery()) {
                    if (rs.next()) {
                        continue;
                    }
                }
                roleLookup.setString(1, user[3]);
                try (ResultSet roleRs = roleLookup.executeQuery()) {
                    if (roleRs.next()) {
                        insert.setString(1, user[0]);
                        insert.setString(2, PasswordHasher.hash(user[1].toCharArray()));
                        insert.setString(3, user[2]);
                        insert.setInt(4, roleRs.getInt(1));
                        insert.executeUpdate();
                    }
                }
            }
        }
    }

    private void seedRoles(Connection conn) throws SQLException {
        String checkSql = "SELECT role_id FROM roles WHERE role_name = ?";
        String insertSql = "INSERT INTO roles (role_name, description) VALUES (?, ?)";
        List<String[]> defaultRoles = List.of(
                new String[]{"Administrator", "Full application administration"},
                new String[]{"Network Engineer", "Monitoring, diagnostics, approved maintenance"},
                new String[]{"Viewer", "Read-only dashboard and reports"}
        );
        try (PreparedStatement check = conn.prepareStatement(checkSql);
             PreparedStatement insert = conn.prepareStatement(insertSql)) {
            for (String[] role : defaultRoles) {
                check.setString(1, role[0]);
                try (ResultSet rs = check.executeQuery()) {
                    if (!rs.next()) {
                        insert.setString(1, role[0]);
                        insert.setString(2, role[1]);
                        insert.executeUpdate();
                    }
                }
            }
        }
    }

    private void seedDepartments(Connection conn) throws SQLException {
        String checkSql = "SELECT department_id FROM departments WHERE department_name = ?";
        String insertSql = "INSERT INTO departments (department_name, description) VALUES (?, ?)";

        try (PreparedStatement check = conn.prepareStatement(checkSql);
             PreparedStatement insert = conn.prepareStatement(insertSql)) {
            for (String dept : DEFAULT_DEPARTMENTS) {
                check.setString(1, dept);
                try (ResultSet rs = check.executeQuery()) {
                    if (!rs.next()) {
                        insert.setString(1, dept);
                        insert.setString(2, dept + " department / logical group");
                        insert.executeUpdate();
                    }
                }
            }
        }
    }

    private static String loadSchemaSql() throws IOException {
        try (InputStream in = DatabaseInitializer.class.getResourceAsStream("/db/schema.sql")) {
            if (in == null) {
                throw new IOException("Schema resource /db/schema.sql not found");
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                return reader.lines().collect(Collectors.joining("\n"));
            }
        }
    }
}
