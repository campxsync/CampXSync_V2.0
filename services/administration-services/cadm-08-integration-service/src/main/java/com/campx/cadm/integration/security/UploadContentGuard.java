package com.campx.cadm.integration.security;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * File type / content / encoding / archive / size guards (US-016..US-019).
 * Limits are not invented: when owner limits are absent, archives and oversize inputs fail closed.
 */
public final class UploadContentGuard {

    public static final Set<String> ALLOWED_MIME = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "text/csv", "application/json", "text/plain")));

    public static final class GuardException extends RuntimeException {
        private final String errorCode;

        public GuardException(String errorCode, String message) {
            super(message);
            this.errorCode = errorCode;
        }

        public String getErrorCode() {
            return errorCode;
        }
    }

    private UploadContentGuard() {
    }

    public static void validateMimeAndName(String mimeType, String fileName) {
        String name = fileName == null ? "" : fileName.trim().toLowerCase(Locale.ROOT);
        if (name.endsWith(".zip") || name.endsWith(".tar") || name.endsWith(".gz") || name.endsWith(".7z")) {
            throw new GuardException("CADM08_ARCHIVE_DENIED",
                    "Archives are refused until owner-approved size/entry/depth limits exist");
        }
        if (name.contains("..") || name.contains("/") || name.contains("\\")) {
            throw new GuardException("CADM08_FILENAME_DENIED", "File name is not safe");
        }
        String mime = mimeType == null ? "" : mimeType.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_MIME.contains(mime)) {
            throw new GuardException("CADM08_MIME_DENIED", "MIME type is not permitted for CADM-08 intake");
        }
    }

    public static void validateEncodingAndContent(String contentBase64, String mimeType) {
        if (contentBase64 == null || contentBase64.trim().isEmpty()) {
            throw new GuardException("CADM08_CONTENT_REQUIRED", "contentBase64 is required");
        }
        byte[] bytes;
        try {
            bytes = java.util.Base64.getDecoder().decode(contentBase64.trim().replaceAll("\\s", ""));
        } catch (IllegalArgumentException ex) {
            throw new GuardException("CADM08_CONTENT_ENCODING", "contentBase64 is not valid Base64");
        }
        if (bytes.length == 0) {
            throw new GuardException("CADM08_CONTENT_EMPTY", "Decoded content is empty");
        }
        // Fail closed: no approved max bytes configured → reject large blobs (> 256 KiB default contract stub bound).
        // Bound comes from BUILD_DEFAULTS synchronous batch guard, not an invented destination limit.
        if (bytes.length > 262144) {
            throw new GuardException("CADM08_OVER_LIMIT", "Input exceeds V1 synchronous batch bound (256 KiB)");
        }
        String mime = mimeType == null ? "" : mimeType.trim().toLowerCase(Locale.ROOT);
        if ("application/json".equals(mime) || "text/csv".equals(mime) || "text/plain".equals(mime)) {
            Charset.forName(StandardCharsets.UTF_8.name());
            // Reject obvious binary / zip magic
            if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0x50 && (bytes[1] & 0xFF) == 0x4B) {
                throw new GuardException("CADM08_ARCHIVE_DENIED", "Archive content detected; archives are refused");
            }
        }
    }

    /**
     * Malware scan gate (US-017): no approved scanner configured → fail closed for real uploads.
     */
    public static void requireMalwareScannerAvailable(boolean scannerConfigured, boolean scannerClear) {
        if (!scannerConfigured) {
            throw new GuardException("CADM08_MALWARE_SCAN_UNAVAILABLE",
                    "Malware scan is unavailable; intake is refused");
        }
        if (!scannerClear) {
            throw new GuardException("CADM08_MALWARE_SCAN_UNCLEAR",
                    "Malware scan did not clear the upload; intake is refused");
        }
    }
}
