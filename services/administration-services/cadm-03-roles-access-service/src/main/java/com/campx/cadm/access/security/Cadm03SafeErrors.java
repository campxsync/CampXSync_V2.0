package com.campx.cadm.access.security;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Client-safe errors for CADM-03 — no stacks, secrets or auth internals.
 */
public final class Cadm03SafeErrors {

    private static final Pattern SECRETISH = Pattern.compile(
            "(?i)(password|passwd|secret|token|bearer\\s+[a-z0-9._\\-]+|apikey|api_key|authorization:\\s*\\S+|jwt)");

    private Cadm03SafeErrors() {
    }

    public static String actionFor(String method, String path) {
        String p = path == null ? "" : path.toLowerCase(Locale.ROOT);
        String m = method == null ? "" : method.toUpperCase(Locale.ROOT);
        if (p.endsWith("/catalogue")) return "View role catalogue";
        if (p.endsWith("/assignments")) return "View role assignments";
        if (p.contains("/assignments/") && "GET".equals(m)) return "View assignment";
        if (p.endsWith("/effective-access")) return "View effective access";
        if (p.endsWith("/overview")) return "Open overview";
        if ("POST".equals(m) || "PATCH".equals(m) || "PUT".equals(m) || "DELETE".equals(m)) {
            return "Roles & Access action";
        }
        return "Roles & Access";
    }

    public static String nextStepFor(String errorCode) {
        String code = errorCode == null ? "" : errorCode;
        if ("CADM03_FORBIDDEN".equals(code) || "CADM03_R03_REFUSED".equals(code)
                || "CADM03_R08_REFUSED".equals(code) || "CADM03_SCOPE_VIOLATION".equals(code)) {
            return "Return to the college dashboard or contact your institute administrator.";
        }
        if ("CADM03_NOT_IMPLEMENTED".equals(code)) {
            return "This action is not available in the current release.";
        }
        if ("CADM03_SERVICE_UNAVAILABLE".equals(code) || "CADM03_AUDIT_UNAVAILABLE".equals(code)) {
            return "Try again shortly. If it continues, share the request reference with support.";
        }
        return "Try again or contact your institute administrator if this continues.";
    }

    public static String scrubForLog(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String scrubbed = SECRETISH.matcher(raw).replaceAll("[redacted]");
        if (scrubbed.length() > 400) {
            scrubbed = scrubbed.substring(0, 400) + "…";
        }
        return scrubbed;
    }

    public static boolean looksUnsafeForClient(String text) {
        if (text == null) return false;
        String t = text.toLowerCase(Locale.ROOT);
        return t.contains("exception")
                || t.contains("stacktrace")
                || t.contains("sqlstate")
                || t.contains("hmac")
                || t.contains("jdbc")
                || SECRETISH.matcher(text).find();
    }

    public static Map<String, Object> envelope(
            String errorCode,
            String detail,
            String method,
            String path,
            String requestReference) {
        String action = actionFor(method, path);
        String next = nextStepFor(errorCode);
        String safeDetail = detail == null || detail.trim().isEmpty() || looksUnsafeForClient(detail)
                ? action + " could not be completed. " + next
                : detail.trim();
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("errorCode", errorCode == null ? "CADM03_ERROR" : errorCode);
        out.put("detail", safeDetail);
        out.put("action", action);
        out.put("nextStep", next);
        out.put("requestReference", requestReference == null ? "" : requestReference);
        return out;
    }
}