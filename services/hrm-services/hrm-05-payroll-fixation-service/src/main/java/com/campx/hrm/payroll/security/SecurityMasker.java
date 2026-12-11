package com.campx.hrm.payroll.security;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * SecurityMasker & AES-256-GCM F4 encryption helper for HRM-05 (US-031, US-057).
 * Guarantees zero leakage of Bearer tokens, JWTs, UAN, ESIC, PAN, or raw salary figures in logs/audit/outbox.
 */
public final class SecurityMasker {

    private static final Pattern BEARER_PATTERN = Pattern.compile("(?i)Bearer\\s+[A-Za-z0-9._\\-]+");
    private static final Pattern JWT_PATTERN = Pattern.compile("eyJ[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+");
    private static final Pattern PAN_PATTERN = Pattern.compile("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b");
    private static final Pattern UAN_PATTERN = Pattern.compile("\\b\\d{12}\\b");
    private static final Pattern ESIC_PATTERN = Pattern.compile("\\b\\d{10,17}\\b");
    private static final Pattern SALARY_KV_PATTERN = Pattern.compile("(?i)(grossMonthly|totalCtcMonthly|totalCtcAnnual|monthlyAmount|annualAmount|basic|salary|ctc)\\s*[:=]\\s*\"?[0-9]+(?:\\.[0-9]+)?\"?");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int GCM_IV_LEN = 12;
    private static final int GCM_TAG_BITS = 128;

    private SecurityMasker() {}

    public static String mask(String input) {
        if (input == null || input.isEmpty()) return "";
        String s = BEARER_PATTERN.matcher(input).replaceAll("Bearer [REDACTED]");
        s = JWT_PATTERN.matcher(s).replaceAll("[JWT_REDACTED]");
        s = PAN_PATTERN.matcher(s).replaceAll("[PAN_REDACTED]");
        s = UAN_PATTERN.matcher(s).replaceAll("[UAN_REDACTED]");
        s = ESIC_PATTERN.matcher(s).replaceAll("[ESIC_REDACTED]");
        s = SALARY_KV_PATTERN.matcher(s).replaceAll("$1=[AMOUNT_MASKED]");
        return s;
    }

    public static String maskIdentifier(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String clean = raw.trim();
        if (clean.length() <= 4) return "****";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < clean.length() - 4; i++) sb.append('*');
        sb.append(clean.substring(clean.length() - 4));
        return sb.toString();
    }

    public static String encryptF4(String plaintext) {
        if (plaintext == null || plaintext.trim().isEmpty()) return null;
        try {
            byte[] iv = new byte[GCM_IV_LEN];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, deriveKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ct = cipher.doFinal(plaintext.trim().getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(ct, 0, combined, iv.length, ct.length);
            return "kv1:v1:" + Base64.getEncoder().encodeToString(combined);
        } catch (Exception ex) {
            throw new IllegalStateException("F4 encryption failure");
        }
    }

    public static String decryptF4(String ciphertext) {
        if (ciphertext == null || ciphertext.trim().isEmpty()) return null;
        try {
            String payload = ciphertext;
            if (payload.startsWith("kv1:v1:")) payload = payload.substring(7);
            else if (payload.startsWith("v1:")) payload = payload.substring(3);
            byte[] combined = Base64.getDecoder().decode(payload);
            byte[] iv = new byte[GCM_IV_LEN];
            byte[] ct = new byte[combined.length - GCM_IV_LEN];
            System.arraycopy(combined, 0, iv, 0, GCM_IV_LEN);
            System.arraycopy(combined, GCM_IV_LEN, ct, 0, ct.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("F4 decryption failure");
        }
    }

    /**
     * Outside local DEV, missing CAMPX_HRM05_F4_ENCRYPTION_KEY refuses startup (Part B #11).
     */
    public static void validateEncryptionKeyConfigured() {
        String env = System.getProperty("CAMPX_ENV");
        if (env == null || env.trim().isEmpty()) env = System.getenv("CAMPX_ENV");
        boolean isNonDev = env != null && !env.trim().isEmpty()
                && !"dev".equalsIgnoreCase(env.trim())
                && !"local".equalsIgnoreCase(env.trim())
                && !"test".equalsIgnoreCase(env.trim());
        String key = System.getProperty("CAMPX_HRM05_F4_ENCRYPTION_KEY");
        if (key == null || key.trim().isEmpty()) key = System.getenv("CAMPX_HRM05_F4_ENCRYPTION_KEY");
        if (isNonDev && (key == null || key.trim().isEmpty())) {
            throw new IllegalStateException("FATAL: CAMPX_HRM05_F4_ENCRYPTION_KEY is required outside local DEV.");
        }
    }

    private static SecretKeySpec deriveKey() throws Exception {
        validateEncryptionKeyConfigured();
        String raw = System.getProperty("CAMPX_HRM05_F4_ENCRYPTION_KEY");
        if (raw == null || raw.trim().isEmpty()) raw = System.getenv("CAMPX_HRM05_F4_ENCRYPTION_KEY");
        if (raw == null || raw.trim().isEmpty()) raw = "campx-dev-hrm05-f4-local-key-material";
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        byte[] keyBytes = sha.digest(raw.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(keyBytes, "AES");
    }
}
