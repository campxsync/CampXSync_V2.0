package com.campx.cadm.directory.security;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Client-safe errors and log scrubbing for CADM-04 (US-008) — never exposes PII, stacks, or secrets.
 */
public final class Cadm04SafeErrors {

    private static final Pattern SECRETISH = Pattern.compile(
            "(?i)(password|passwd|secret|token|bearer\\s+[a-z0-9._\\-]+|apikey|api_key|authorization:\\s*\\S+|jwt)");
    private static final Pattern EMAILISH = Pattern.compile("[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}");
    private static final Pattern PHONEISH = Pattern.compile("(\\+?\\d[\\d\\s\\-]{7,}\\d)");

    private Cadm04SafeErrors() {
    }

    public static String actionFor(String method, String path) {
        String p = path == null ? "" : path.toLowerCase(Locale.ROOT);
        String m = method == null ? "" : method.toUpperCase(Locale.ROOT);
        if (p.contains("/students")) return "Student directory lookup";
        if (p.contains("/faculty")) return "Faculty directory lookup";
        if (p.contains("/quality") || p.contains("/findings")) return "Directory quality workflow";
        if (p.contains("/corrections")) return "Correction referral workflow";
        if (p.contains("/account-links") || p.contains("/links")) return "Account link request";
        if (p.endsWith("/overview")) return "Directory overview";
        if ("POST".equals(m) || "PATCH".equals(m) || "PUT".equals(m) || "DELETE".equals(m)) {
            return "Directory action";
        }
        return "Administrative Directory";
    }

    public static String nextStepFor(String errorCode) {
        String code = errorCode == null ? "" : errorCode;
        if ("CADM04_FORBIDDEN".equals(code) || "CADM04_R03_REFUSED".equals(code)
                || "CADM04_R28_REFUSED".equals(code) || "CADM04_SCOPE_VIOLATION".equals(code)
                || "CADM04_ROLE_NOT_ALLOWLISTED".equals(code) || "CADM04_ALLOWLIST_EMPTY".equals(code)) {
            return "Contact your college or institute administrator if you believe you need directory access.";
        }
        if ("CADM04_SOURCE_UNAVAILABLE".equals(code) || "CADM04_HRM_UNAVAILABLE".equals(code)
                || "CADM04_AUDIT_UNAVAILABLE".equals(code)) {
            return "The authoritative source or audit service is unavailable. Try again shortly.";
        }
        if ("CADM04_EXPORT_DISABLED".equals(code) || "CADM04_BULK_DISABLED".equals(code)) {
            return "This capability is disabled in V1.";
        }
        return "Try again or share the request reference with support if this continues.";
    }

    public static String scrubForLog(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String scrubbed = SECRETISH.matcher(raw).replaceAll("[redacted]");
        scrubbed = EMAILISH.matcher(scrubbed).replaceAll("[redacted-email]");
        scrubbed = PHONEISH.matcher(scrubbed).replaceAll("[redacted-phone]");
        if (scrubbed.length() > 300) {
            scrubbed = scrubbed.substring(0, 300) + "...";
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
                : scrubForLog(detail.trim());
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("errorCode", errorCode == null ? "CADM04_ERROR" : errorCode);
        out.put("message", safeDetail);
        out.put("action", action);
        out.put("requestReference", requestReference == null ? "" : requestReference);
        return out;
    }
}
