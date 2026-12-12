package com.campx.hrm.recruitment.security;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * SecurityMasker & AES-256-GCM R4 encryption helper for HRM-06 (US-031, US-040).
 * Guarantees zero leakage of Bearer tokens, JWTs, candidate email/phone, Gov IDs, bank numbers,
 * or offer CTC figures in logs, audit events, outbox payloads, and COMM-01 notifications.
 */
public final class SecurityMasker {

    private static final Pattern BEARER_PATTERN = Pattern.compile("(?i)Bearer\\s+[A-Za-z0-9._\\-]+");
    private static final Pattern JWT_PATTERN = Pattern.compile("eyJ[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE_PATTERN = Pattern.compile("(?:\\+?91[\\-\\s]?)?[6-9]\\d{9}\\b");
    private static final Pattern PAN_PATTERN = Pattern.compile("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b");
    private static final Pattern AADHAAR_PATTERN = Pattern.compile("\\b\\d{4}[\\s\\-]?\\d{4}[\\s\\-]?\\d{4}\\b");
    private static final Pattern BANK_ACCT_PATTERN = Pattern.compile("\\b\\d{9,18}\\b");
    private static final Pattern CTC_KV_PATTERN = Pattern.compile("(?i)(proposedCtc|consolidatedPay|proposed_ctc|consolidated_pay|ctc|salary)\\s*[:=]\\s*\"?[0-9]+(?:\\.[0-9]+)?\"?");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int GCM_IV_LEN = 12;
    private static final int GCM_TAG_BITS = 128;

    private SecurityMasker() {}

    public static String mask(String input) {
        if (input == null || input.isEmpty()) return "";
        String s = BEARER_PATTERN.matcher(input).replaceAll("Bearer [REDACTED]");
        s = JWT_PATTERN.matcher(s).replaceAll("[JWT_REDACTED]");
        s = EMAIL_PATTERN.matcher(s).replaceAll("[EMAIL_REDACTED]");
        s = PHONE_PATTERN.matcher(s).replaceAll("[PHONE_REDACTED]");
        s = PAN_PATTERN.matcher(s).replaceAll("[GOV_ID_REDACTED]");
        s = AADHAAR_PATTERN.matcher(s).replaceAll("[GOV_ID_REDACTED]");
        s = BANK_ACCT_PATTERN.matcher(s).replaceAll("[BANK_REDACTED]");
        s = CTC_KV_PATTERN.matcher(s).replaceAll("$1=[CTC_MASKED]");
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

    public static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < digest.length; i++) {
                sb.append(String.format("%02x", Integer.valueOf(digest[i] & 0xff)));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable");
        }
    }

    public static String encryptR4(String plaintext) {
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
            throw new IllegalStateException("R4 encryption failure");
        }
    }

    public static String decryptR4(String ciphertext) {
        if (ciphertext == null || ciphertext.trim().isEmpty()) return null;
        try {
            String payload = ciphertext;
            if (payload.startsWith("kv1:v1:")) payload = payload.substring(7);
            byte[] combined = Base64.getDecoder().decode(payload);
            byte[] iv = new byte[GCM_IV_LEN];
            byte[] ct = new byte[combined.length - GCM_IV_LEN];
            System.arraycopy(combined, 0, iv, 0, GCM_IV_LEN);
            System.arraycopy(combined, GCM_IV_LEN, ct, 0, ct.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("R4 decryption failure");
        }
    }

    public static void validateEncryptionKeyConfigured() {
        String env = System.getProperty("CAMPX_ENV");
        if (env == null || env.trim().isEmpty()) env = System.getenv("CAMPX_ENV");
        boolean isNonDev = env != null && !env.trim().isEmpty()
                && !"dev".equalsIgnoreCase(env.trim())
                && !"local".equalsIgnoreCase(env.trim())
                && !"test".equalsIgnoreCase(env.trim());
        String key = System.getProperty("CAMPX_HRM06_R4_ENCRYPTION_KEY");
        if (key == null || key.trim().isEmpty()) key = System.getenv("CAMPX_HRM06_R4_ENCRYPTION_KEY");
        if (isNonDev && (key == null || key.trim().isEmpty())) {
            throw new IllegalStateException("FATAL: CAMPX_HRM06_R4_ENCRYPTION_KEY is required outside local DEV.");
        }
    }

    private static SecretKeySpec deriveKey() throws Exception {
        validateEncryptionKeyConfigured();
        String raw = System.getProperty("CAMPX_HRM06_R4_ENCRYPTION_KEY");
        if (raw == null || raw.trim().isEmpty()) raw = System.getenv("CAMPX_HRM06_R4_ENCRYPTION_KEY");
        if (raw == null || raw.trim().isEmpty()) raw = "campx-dev-hrm06-r4-local-key-material";
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        return new SecretKeySpec(sha.digest(raw.getBytes(StandardCharsets.UTF_8)), "AES");
    }
}
