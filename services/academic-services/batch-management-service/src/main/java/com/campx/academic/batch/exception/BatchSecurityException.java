package com.campx.academic.batch.exception;

/**
 * Trusted-identity and permission failures for ACD-04 Batch Management (HTTP 401/403).
 */
public class BatchSecurityException extends BatchException {

    public BatchSecurityException(int status, String errorCode, String message) {
        super(errorCode, message, status);
    }

    public static BatchSecurityException unauthorized(String message) {
        return new BatchSecurityException(401, "ACD4_UNAUTHORIZED", message);
    }

    public static BatchSecurityException permissionDenied(String permissionCode) {
        return new BatchSecurityException(403, "ACD4_FORBIDDEN",
                "Missing or denied permission: " + permissionCode);
    }

    public static BatchSecurityException wrongPermissionFamily(String permissionCode) {
        return new BatchSecurityException(403, "ACD4_WRONG_PERMISSION_FAMILY",
                "Batch Management requires acd07.* permission keys; rejected: " + permissionCode);
    }

    public static BatchSecurityException adm09BypassRejected(String permissionCode) {
        return new BatchSecurityException(403, "ACD4_ADM09_BYPASS_REJECTED",
                "adm09.* must not authorize ACD Batch operations; rejected: " + permissionCode);
    }
}
