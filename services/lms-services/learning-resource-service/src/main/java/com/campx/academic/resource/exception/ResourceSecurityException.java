package com.campx.academic.resource.exception;

/** Trusted-identity and lms07 permission failures for ACD-08 (HTTP 401/403). */
public class ResourceSecurityException extends ResourceException {

    public ResourceSecurityException(int status, String errorCode, String message) {
        super(status, errorCode, message);
    }

    public static ResourceSecurityException unauthorized(String message) {
        return new ResourceSecurityException(401, "ACD_RESOURCE_UNAUTHORIZED", message);
    }

    public static ResourceSecurityException permissionDenied(String permissionCode) {
        return new ResourceSecurityException(403, "ACD_RESOURCE_FORBIDDEN",
                "Missing or denied permission: " + permissionCode);
    }

    public static ResourceSecurityException wrongPermissionFamily(String permissionCode) {
        return new ResourceSecurityException(403, "ACD_RESOURCE_WRONG_PERMISSION_FAMILY",
                "Learning Resources require lms07.* (or lms.*) permission keys; rejected: " + permissionCode);
    }

    public static ResourceSecurityException wrongResourceType(String attempted) {
        return new ResourceSecurityException(403, "ACD_RESOURCE_WRONG_RESOURCE_TYPE",
                "Learning Resources require resource type LEARNING_RESOURCE; rejected: " + attempted);
    }
}