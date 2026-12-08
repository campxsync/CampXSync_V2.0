package com.campx.cadm.auditcompliance.security;

import com.campx.cadm.auditcompliance.fixture.SyntheticFixtureSource;

public final class Cadm07SafeErrors {
    private Cadm07SafeErrors() {
    }

    public static String sanitize(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "Unable to complete the Audit & Compliance request.";
        }
        if (raw.contains(SyntheticFixtureSource.MARKER_PREFIX)) {
            return "A CADM-07 service error occurred. Please check correlation ID in logs.";
        }
        String lower = raw.toLowerCase();
        if (lower.contains("sql") || lower.contains("jdbc") || lower.contains("hikari")
                || lower.contains("exception") || lower.contains("password") || lower.contains("token")
                || lower.contains("secret") || lower.contains("bearer")) {
            return "A CADM-07 service error occurred. Please check correlation ID in logs.";
        }
        return raw.length() > 240 ? raw.substring(0, 240) : raw;
    }

    public static boolean containsSyntheticMarker(String raw) {
        return raw != null && raw.contains(SyntheticFixtureSource.MARKER_PREFIX);
    }
}