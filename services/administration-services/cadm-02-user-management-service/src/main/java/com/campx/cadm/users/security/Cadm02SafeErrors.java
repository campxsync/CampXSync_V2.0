package com.campx.cadm.users.security;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * CADM-02-US-033 — client-safe errors: name the action, offer a next step,
 * include a request reference; never surface stacks, secrets or auth internals.
 */
public final class Cadm02SafeErrors {

    private static final Pattern SECRETISH = Pattern.compile(
            "(?i)(password|passwd|secret|token|bearer\\s+[a-z0-9._\\-]+|apikey|api_key|authorization:\\s*\\S+|jwt)");

    private Cadm02SafeErrors() {
    }

    public static String actionFor(String method, String path) {
        String p = path == null ? "" : path.toLowerCase(Locale.ROOT);
        String m = method == null ? "" : method.toUpperCase(Locale.ROOT);
        if (p.contains("/invite")) return "Invite user";
        if (p.endsWith("/deactivate")) return "Deactivate account";
        if (p.endsWith("/reactivate")) return "Reactivate account";
        if (p.contains("/history")) return "View history";
        if ("PATCH".equals(m) && p.contains("/users/")) return "Edit display fields";
        if (p.contains("/users/") && "GET".equals(m)) return "View account";
        if (p.endsWith("/users") && "GET".equals(m)) return "List users";
        if (p.endsWith("/overview")) return "Open overview";
        if (p.contains("/auth/capabilities")) return "Read Auth capabilities";
        return "User administration";
    }

    public static String nextStepFor(String errorCode) {
        String code = errorCode == null ? "" : errorCode;
        if ("CADM02_VERSION_CONFLICT".equals(code)) {
            return "Reload the account, review the current values, then try again.";
        }
        if ("CADM02_AUTHORITY_REVOKED".equals(code) || "CADM02_FORBIDDEN".equals(code)
                || "CADM02_R03_REFUSED".equals(code) || "CADM02_SCOPE_VIOLATION".equals(code)) {
            return "Return to the overview or contact your institute administrator.";
        }
        if ("CADM02_HANDOVER_REQUIRED".equals(code)) {
            return "Complete college handover, then reopen User Administration.";
        }
        if ("CADM02_BAD_REQUEST".equals(code)) {
            return "Correct the highlighted fields and submit again.";
        }
        if ("CADM02_NOT_FOUND".equals(code)) {
            return "Return to the user list and open a current account.";
        }
        if ("CADM02_AUTH_UNAVAILABLE".equals(code) || "CADM02_AUDIT_UNAVAILABLE".equals(code)
                || "CADM02_SERVICE_UNAVAILABLE".equals(code)) {
            return "Try again shortly. If it continues, share the request reference with support.";
        }
        return "Try again or contact your institute administrator if this continues.";
    }

    /** Scrub secrets from server-side log text; never throw. */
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
        // Ensure next-step language is present without duplicating long copy.
        if (!safeDetail.toLowerCase(Locale.ROOT).contains("try")
                && !safeDetail.toLowerCase(Locale.ROOT).contains("reload")
                && !safeDetail.toLowerCase(Locale.ROOT).contains("return")
                && !safeDetail.toLowerCase(Locale.ROOT).contains("correct")) {
            safeDetail = safeDetail + " " + next;
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("errorCode", errorCode == null ? "CADM02_ERROR" : errorCode);
        out.put("detail", safeDetail);
        out.put("action", action);
        out.put("nextStep", next);
        out.put("requestReference", requestReference == null ? "" : requestReference);
        return out;
    }
}
