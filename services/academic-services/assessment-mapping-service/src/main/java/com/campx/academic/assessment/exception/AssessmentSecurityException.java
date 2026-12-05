package com.campx.academic.assessment.exception;

/** Trusted-identity and permission failures for ACD-09 (HTTP 401/403). */
public class AssessmentSecurityException extends AssessmentException {

    public AssessmentSecurityException(int status, String errorCode, String message) {
        super(status, errorCode, message);
    }

    public static AssessmentSecurityException unauthorized(String message) {
        return new AssessmentSecurityException(401, "ACD9_UNAUTHORIZED", message);
    }

    public static AssessmentSecurityException permissionDenied(String permissionCode) {
        return new AssessmentSecurityException(403, "ACD9_FORBIDDEN",
                "Missing or denied permission: " + permissionCode);
    }

    public static AssessmentSecurityException wrongPermissionFamily(String permissionCode) {
        return new AssessmentSecurityException(403, "ACD9_WRONG_PERMISSION_FAMILY",
                "Assessment Mapping requires acd09.* permission keys; rejected: " + permissionCode);
    }

    public static AssessmentSecurityException wrongResourceType(String attempted) {
        return new AssessmentSecurityException(403, "ACD9_WRONG_RESOURCE_TYPE",
                "Assessment Mapping requires resource type ASSESSMENT; rejected: " + attempted);
    }
}
