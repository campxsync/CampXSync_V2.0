package com.campx.cadm.reporting.security;

public final class Cadm06SafeErrors {
    private Cadm06SafeErrors() {
    }

    public static String sanitize(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "Unable to complete the reporting request.";
        }
        String lower = raw.toLowerCase();
        if (lower.contains("sql") || lower.contains("jdbc") || lower.contains("hikari")
                || lower.contains("exception") || lower.contains("password") || lower.contains("token")) {
            return "A reporting service error occurred. Please check correlation ID in logs.";
        }
        return raw.length() > 240 ? raw.substring(0, 240) : raw;
    }
}
