package com.enterprise.enms.database;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

/**
 * Establishes JDBC connections to the ENMS database.
 * Configuration precedence: Environment variables ({@code ENMS_DB_URL}, {@code ENMS_DB_USER}, {@code ENMS_DB_PASSWORD})
 * &gt; {@code /config/db.properties} &gt; local defaults.
 */
public class DatabaseConnection {

    private static final Logger log = LoggerFactory.getLogger(DatabaseConnection.class);

    public static final String ENV_DB_URL = "ENMS_DB_URL";
    public static final String ENV_DB_USER = "ENMS_DB_USER";
    public static final String ENV_DB_PASSWORD = "ENMS_DB_PASSWORD";

    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/enterprise_network_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";

    private final String url;
    private final String user;
    private final String password;

    public DatabaseConnection() {
        Properties props = loadDefaultProperties();
        Map<String, String> env = System.getenv();
        this.url = firstNonBlank(env.get(ENV_DB_URL), props.getProperty("db.url"), DEFAULT_URL);
        this.user = firstNonBlank(env.get(ENV_DB_USER), props.getProperty("db.user"), "root");
        this.password = firstNonBlank(env.get(ENV_DB_PASSWORD), props.getProperty("db.password"), "");
    }

    public DatabaseConnection(String url, String user, String password) {
        this.url = Objects.requireNonNull(url, "url must not be null");
        this.user = Objects.requireNonNull(user, "user must not be null");
        this.password = password != null ? password : "";
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    public boolean testConnection() {
        try (Connection conn = getConnection()) {
            return conn.isValid(3);
        } catch (SQLException ex) {
            log.debug("Database connectivity check failed: {}", ex.getMessage());
            return false;
        }
    }

    public String getUrl() {
        return url;
    }

    public String getUser() {
        return user;
    }

    private static String firstNonBlank(String envVal, String propVal, String fallback) {
        if (envVal != null && !envVal.isBlank()) {
            return envVal.trim();
        }
        if (propVal != null && !propVal.isBlank()) {
            return propVal.trim();
        }
        return fallback;
    }

    private static Properties loadDefaultProperties() {
        Properties props = new Properties();
        try (InputStream in = DatabaseConnection.class.getResourceAsStream("/config/db.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException ignored) {
            // Fall back to defaults.
        }
        return props;
    }
}
