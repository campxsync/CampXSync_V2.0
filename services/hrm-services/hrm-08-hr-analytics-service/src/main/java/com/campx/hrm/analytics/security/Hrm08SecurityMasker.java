package com.campx.hrm.analytics.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Security masking & per-tenant HMAC-SHA256 subject_token generator (US-010, US-039).
 * Never logs Bearer tokens, JWTs, HMAC keys, raw PII, or query result rows.
 */
public final class Hrm08SecurityMasker {

    private static final Pattern BEARER_PATTERN = Pattern.compile("(?i)Bearer\\s+[A-Za-z0-9\\-._~+/]+=*");
    private static final Pattern JWT_PATTERN = Pattern.compile("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");
    private static final Pattern SIGNED_URL_PATTERN = Pattern.compile("(?i)https?://[^\\s\"']*?(?:/signed/[^\\s\"']+|[?&](?:token|sig|signature|expires)=[^\\s\"']+)");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE_PATTERN = Pattern.compile("\\+?\\d[\\d\\s\\-]{8,14}\\d");
    private static final Pattern PAN_PATTERN = Pattern.compile("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b");

    private Hrm08SecurityMasker() {}

    public static String maskForLog(String input) {
        if (input == null) return "";
        String out = BEARER_PATTERN.matcher(input).replaceAll("Bearer [REDACTED]");
        out = JWT_PATTERN.matcher(out).replaceAll("[JWT_REDACTED]");
        out = SIGNED_URL_PATTERN.matcher(out).replaceAll("[SIGNED_URL_REDACTED]");
        out = EMAIL_PATTERN.matcher(out).replaceAll("[EMAIL_REDACTED]");
        out = PHONE_PATTERN.matcher(out).replaceAll("[PHONE_REDACTED]");
        out = PAN_PATTERN.matcher(out).replaceAll("[ID_REDACTED]");
        return out;
    }

    /**
     * Recursively masks string values in parsed JSON structures (Maps/Lists) without corrupting
     * numeric JSON fields or UUID-bearing keys.
     */
    @SuppressWarnings("unchecked")
    public static Object maskObjectRecursively(Object obj) {
        if (obj == null) return null;
        if (obj instanceof String) {
            return maskForLog((String) obj);
        }
        if (obj instanceof java.util.Map) {
            java.util.Map<String, Object> in = (java.util.Map<String, Object>) obj;
            java.util.Map<String, Object> out = new java.util.LinkedHashMap<String, Object>();
            for (java.util.Map.Entry<String, Object> e : in.entrySet()) {
                out.put(e.getKey(), maskObjectRecursively(e.getValue()));
            }
            return out;
        }
        if (obj instanceof java.util.List) {
            java.util.List<Object> in = (java.util.List<Object>) obj;
            java.util.List<Object> out = new java.util.ArrayList<Object>(in.size());
            for (Object item : in) {
                out.add(maskObjectRecursively(item));
            }
            return out;
        }
        return obj;
    }

    /**
     * Derives a non-reversible per-tenant HMAC-SHA256 subject_token for hrm.analytics_workforce_snapshots.
     * Master key is read strictly from environment/system property (never persisted in DB or logged).
     * Fails closed outside dev/test environments when HRM08_TOKEN_HMAC_MASTER_KEY is unset.
     */
    public static String deriveSubjectToken(UUID tenantId, UUID employeeId) {
        if (tenantId == null || employeeId == null) {
            throw new IllegalArgumentException("tenantId and employeeId are required to derive subject_token");
        }
        String masterKey = firstNonBlank(
                System.getProperty("hrm08.token.hmac.key"),
                System.getenv("HRM08_TOKEN_HMAC_MASTER_KEY"),
                System.getenv("CAMPX_INTERNAL_SECRET")
        );
        if (masterKey == null) {
            String env = firstNonBlank(System.getProperty("hrm08.env"), System.getenv("CAMPX_ENV"), "dev");
            boolean requireKey = "true".equalsIgnoreCase(System.getProperty("hrm08.requireMasterKey"))
                    || "true".equalsIgnoreCase(System.getenv("HRM08_REQUIRE_MASTER_KEY"))
                    || (!"dev".equalsIgnoreCase(env) && !"test".equalsIgnoreCase(env) && !"local".equalsIgnoreCase(env));
            if (requireKey) {
                throw new IllegalStateException("HRM08_TOKEN_HMAC_MASTER_KEY is required outside dev/test environments (fail-closed).");
            }
            masterKey = "campx-dev-hrm08-ephemeral-fallback-key";
        }
        byte[] tenantKey = hmacSha256(masterKey.getBytes(StandardCharsets.UTF_8),
                ("hrm08-tenant-key:" + tenantId.toString()).getBytes(StandardCharsets.UTF_8));
        byte[] tokenBytes = hmacSha256(tenantKey,
                ("emp:" + employeeId.toString()).getBytes(StandardCharsets.UTF_8));
        return toHex(tokenBytes);
    }

    private static byte[] hmacSha256(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    private static String firstNonBlank(String... vals) {
        for (String v : vals) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return null;
    }
}
