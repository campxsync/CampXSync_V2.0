package com.campx.academic.curriculum.exception;

/**
 * Trusted-identity and permission failures for ACD-02 (HTTP 401/403).
 */
public class CurriculumSecurityException extends CurriculumException {

    public CurriculumSecurityException(int status, String errorCode, String message) {
        super(status, errorCode, message);
    }

    public static CurriculumSecurityException unauthorized(String message) {
        return new CurriculumSecurityException(401, "ACD2_UNAUTHORIZED", message);
    }

    public static CurriculumSecurityException permissionDenied(String permissionCode) {
        return new CurriculumSecurityException(403, "ACD2_FORBIDDEN",
                "Missing or denied permission: " + permissionCode);
    }

    public static CurriculumSecurityException wrongPermissionFamily(String permissionCode) {
        return new CurriculumSecurityException(403, "ACD2_WRONG_PERMISSION_FAMILY",
                "Curriculum Management requires acd03.* permission keys; rejected: " + permissionCode);
    }

    /**
     * G-AUTH-02: Course-typed grant/operation must not authorize Curriculum endpoints.
     */
    public static CurriculumSecurityException wrongResourceType(String attempted) {
        return new CurriculumSecurityException(403, "ACD2_WRONG_RESOURCE_TYPE",
                "Curriculum Management requires resource type CURRICULUM; rejected: " + attempted);
    }
}
