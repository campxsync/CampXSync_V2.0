package com.campx.cadm.integration.security;

public final class Cadm08SafeErrors {
    private Cadm08SafeErrors() {
    }

    public static String sanitize(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "Unable to complete the integration request.";
        }
        String lower = raw.toLowerCase();
        if (lower.contains("sql") || lower.contains("jdbc") || lower.contains("hikari")
                || lower.contains("exception") || lower.contains("password") || lower.contains("token")) {
            return "A integration service error occurred. Please check correlation ID in logs.";
        }
        return raw.length() > 240 ? raw.substring(0, 240) : raw;
    }
}
