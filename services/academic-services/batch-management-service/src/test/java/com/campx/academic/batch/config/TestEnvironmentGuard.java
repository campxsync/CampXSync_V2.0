package com.campx.academic.batch.config;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * DEV-only guard for ACD-04 live PostgreSQL tests (project ref azulbaxszsqxymqmlwfe).
 */
public final class TestEnvironmentGuard {

    public static final String APPROVED_DEV_PROJECT_REF = "azulbaxszsqxymqmlwfe";
    public static final String PRODUCTION_PROJECT_REF = "ekspahbsbwdpraaqfqui";
    public static final String PROHIBITED_LEGACY_STAGING_REF = "kpwdvvcschankgggitnj";

    private TestEnvironmentGuard() {}

    public static boolean isLivePostgresEnabled() {
        String flag = System.getProperty("campx.live.pg");
        if (flag == null || flag.trim().isEmpty()) {
            flag = System.getenv("CAMPX_LIVE_PG");
        }
        if (flag == null || !("1".equals(flag.trim()) || "true".equalsIgnoreCase(flag.trim()))) {
            return false;
        }
        String jdbc = firstNonBlank(
                System.getProperty("campx.db.url"),
                System.getenv("SUPABASE_JDBC_URL"),
                System.getenv("CAMPX_DB_URL"));
        String user = firstNonBlank(
                System.getProperty("campx.db.user"),
                System.getenv("SUPABASE_DB_USER"),
                System.getenv("CAMPX_DB_USER"));
        try {
            validateStagingConfiguration(jdbc, user == null ? "postgres" : user);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public static void validateStagingConfiguration(String jdbcUrl, String username) {
        if (jdbcUrl == null || jdbcUrl.trim().isEmpty()) {
            throw new IllegalStateException("Missing JDBC URL for live integration tests");
        }
        String trimmedUrl = jdbcUrl.trim();
        String trimmedUser = username != null ? username.trim() : "";
        if (trimmedUrl.contains(PRODUCTION_PROJECT_REF) || trimmedUser.contains(PRODUCTION_PROJECT_REF)) {
            throw new IllegalStateException("Production project ref forbidden");
        }
        if (trimmedUrl.contains(PROHIBITED_LEGACY_STAGING_REF) || trimmedUser.contains(PROHIBITED_LEGACY_STAGING_REF)) {
            throw new IllegalStateException("Legacy staging ref forbidden");
        }
        if (!trimmedUrl.contains(APPROVED_DEV_PROJECT_REF)) {
            throw new IllegalStateException("JDBC URL must target DEV ref " + APPROVED_DEV_PROJECT_REF);
        }
        if (!trimmedUrl.startsWith("jdbc:postgresql://")) {
            throw new IllegalStateException("Malformed PostgreSQL JDBC URL");
        }
        try {
            URI uri = new URI(trimmedUrl.substring(5));
            String host = uri.getHost();
            if (host == null || host.contains("localhost") || host.contains("127.0.0.1")) {
                throw new IllegalStateException("Localhost JDBC host forbidden for live tests");
            }
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Unable to parse JDBC URL host");
        }
    }

    private static String firstNonBlank(String... values) {
        if (values == null) return null;
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return null;
    }
}
