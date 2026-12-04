package com.campx.cadm.resources.config;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Properties;

public class DatabaseConfig {
    private static final String DEFAULT_PROPERTIES_FILE = "campx-database.properties";
    private static final String FALLBACK_PROPERTIES_FILE = "application.properties";

    private String jdbcUrl;
    private String username;
    private String password;
    private String driverClassName = "org.postgresql.Driver";
    private int maximumPoolSize = 10;
    private int minimumIdle = 2;
    private long connectionTimeoutMs = 30000L;
    private long idleTimeoutMs = 600000L;
    private long maxLifetimeMs = 1800000L;
    private String poolName = "CampXSync-Cadm05-Pool";

    public static DatabaseConfig load() {
        DatabaseConfig config = new DatabaseConfig();
        Properties props = new Properties();
        loadProperties(props, DEFAULT_PROPERTIES_FILE);
        if (props.isEmpty()) {
            loadProperties(props, FALLBACK_PROPERTIES_FILE);
        }
        config.setJdbcUrl(normalizeJdbcUrl(resolve(props,
                new String[]{"campx.db.url", "db.url", "database.url", "supabase.db.url", "supabase.url"},
                new String[]{"CAMPX_DB_URL", "DATABASE_URL", "DB_URL", "SUPABASE_DB_URL", "SUPABASE_JDBC_URL", "SUPABASE_URL"},
                "jdbc:postgresql://localhost:5432/postgres")));
        config.setUsername(resolve(props,
                new String[]{"campx.db.username", "db.username", "database.username", "supabase.user", "supabase.db.user"},
                new String[]{"CAMPX_DB_USERNAME", "DB_USERNAME", "DB_USER", "SUPABASE_DB_USER", "SUPABASE_USER", "POSTGRES_USER"},
                "postgres"));
        config.setPassword(resolve(props,
                new String[]{"campx.db.password", "db.password", "database.password", "supabase.password", "supabase.db.password"},
                new String[]{"CAMPX_DB_PASSWORD", "DB_PASSWORD", "SUPABASE_PASSWORD", "POSTGRES_PASSWORD"},
                ""));
        return config;
    }

    private static String normalizeJdbcUrl(String url) {
        if (url == null || url.trim().isEmpty()) return url;
        String trimmed = url.trim();
        if (trimmed.startsWith("postgres://")) {
            return "jdbc:postgresql://" + trimmed.substring("postgres://".length());
        }
        if (trimmed.startsWith("postgresql://")) {
            return "jdbc:postgresql://" + trimmed.substring("postgresql://".length());
        }
        return trimmed;
    }

    private static void loadProperties(Properties props, String path) {
        if (path == null || path.trim().isEmpty()) return;
        File file = new File(path);
        if (file.exists() && file.canRead()) {
            try (InputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (Exception ignored) {
            }
        } else {
            try (InputStream in = DatabaseConfig.class.getClassLoader().getResourceAsStream(path)) {
                if (in != null) props.load(in);
            } catch (Exception ignored) {
            }
        }
    }

    private static String resolve(Properties props, String[] sysProps, String[] envVars, String defaultValue) {
        for (String sysProp : sysProps) {
            String val = System.getProperty(sysProp);
            if (val != null && !val.trim().isEmpty()) return val.trim();
        }
        for (String envVar : envVars) {
            String val = System.getenv(envVar);
            if (val != null && !val.trim().isEmpty()) return val.trim();
        }
        if (props != null) {
            for (String sysProp : sysProps) {
                String val = props.getProperty(sysProp);
                if (val != null && !val.trim().isEmpty()) return val.trim();
            }
        }
        return defaultValue;
    }

    public String getJdbcUrl() { return jdbcUrl; }
    public void setJdbcUrl(String jdbcUrl) { this.jdbcUrl = jdbcUrl; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getDriverClassName() { return driverClassName; }
    public int getMaximumPoolSize() { return maximumPoolSize; }
    public int getMinimumIdle() { return minimumIdle; }
    public long getConnectionTimeoutMs() { return connectionTimeoutMs; }
    public long getIdleTimeoutMs() { return idleTimeoutMs; }
    public long getMaxLifetimeMs() { return maxLifetimeMs; }
    public String getPoolName() { return poolName; }
}
