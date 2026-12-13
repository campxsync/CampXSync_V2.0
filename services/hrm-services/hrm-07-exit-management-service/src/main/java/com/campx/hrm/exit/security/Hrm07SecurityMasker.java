package com.campx.hrm.exit.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * Sensitive-field masker & SHA-256 OTP/token helper for HRM-07 (US-010, US-029, US-041).
 * Strips Bearer tokens, JWTs, raw OTPs, emails, phones, E3 exit-interview narratives,
 * and termination rationales from logs, errors, and notification payloads.
 */
public final class Hrm07SecurityMasker {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern BEARER_PATTERN = Pattern.compile("(?i)Bearer\\s+[A-Za-z0-9._~+/=-]+");
    private static final Pattern JWT_PATTERN = Pattern.compile("eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE_PATTERN = Pattern.compile("(?<!\\d)(?:\\+91[-\\s]?)?[6-9]\\d{9}(?!\\d)");
    private static final Pattern OTP_KV_PATTERN = Pattern.compile("(?i)(otp|verificationCode|token|password|secret)\\s*[:=]\\s*\"?[^\\s\",}]+\"?");
    private static final Pattern E3_KV_PATTERN = Pattern.compile("(?i)(responsesJson|exitFeedback|narrative|terminationRationale)\\s*[:=]\\s*\"?[^\",}]+\"?");

    private Hrm07SecurityMasker() {}

    public static String maskSensitive(String input) {
        if (input == null || input.isEmpty()) return "";
        String out = BEARER_PATTERN.matcher(input).replaceAll("Bearer [REDACTED]");
        out = JWT_PATTERN.matcher(out).replaceAll("[JWT_REDACTED]");
        out = OTP_KV_PATTERN.matcher(out).replaceAll("$1=[REDACTED]");
        out = E3_KV_PATTERN.matcher(out).replaceAll("$1=[E3_REDACTED]");
        out = EMAIL_PATTERN.matcher(out).replaceAll("[EMAIL_REDACTED]");
        out = PHONE_PATTERN.matcher(out).replaceAll("[PHONE_REDACTED]");
        return out;
    }

    public static String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "[REDACTED]";
        int at = email.indexOf('@');
        if (at <= 2) return "***" + email.substring(at);
        return email.substring(0, 2) + "***" + email.substring(at);
    }

    public static String generateSixDigitOtp() {
        int code = 100000 + RANDOM.nextInt(900000);
        return String.valueOf(code);
    }

    /**
     * Generates a >= 192-bit (32+ char URL-safe) high-entropy random verification/download code (US-029).
     */
    public static String generateHighEntropyCode() {
        byte[] bytes = new byte[24]; // 192 bits >= 128-bit requirement
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (int i = 0; i < digest.length; i++) {
                sb.append(String.format("%02x", Integer.valueOf(digest[i] & 0xff)));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
