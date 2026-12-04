package com.campx.cadm.resources.security;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Sanitized error envelopes for CADM-05 (US-008: zero secrets, keys, stack traces, or full source payloads).
 */
public final class Cadm05SafeErrors {
    private Cadm05SafeErrors() {
    }

    public static Map<String, Object> envelope(int status, String code, String message, String traceId) {
        Map<String, Object> err = new LinkedHashMap<String, Object>();
        err.put("status", Integer.valueOf(status));
        err.put("code", code == null ? "CADM05_ERROR" : code);
        err.put("message", sanitize(message));
        if (traceId != null && !traceId.trim().isEmpty()) {
            err.put("traceId", traceId);
        }
        return err;
    }

    public static String sanitize(String msg) {
        if (msg == null || msg.trim().isEmpty()) {
            return "The requested operation could not be completed.";
        }
        String clean = msg.replaceAll("(?i)(bearer|password|secret|token|key|hmac|signature)\\s*[:=]\\s*\\S+", "[REDACTED]");
        if (clean.length() > 240) {
            return clean.substring(0, 240);
        }
        return clean;
    }
}
