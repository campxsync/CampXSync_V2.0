package com.campx.academic.calendar.exception;

/** Trusted-identity and permission failures for ACD-07 (HTTP 401/403). */
public class CalendarSecurityException extends CalendarException {

    public CalendarSecurityException(int status, String errorCode, String message) {
        super(message, errorCode, status);
    }

    public static CalendarSecurityException unauthorized(String message) {
        return new CalendarSecurityException(401, "ACD7_UNAUTHORIZED", message);
    }

    public static CalendarSecurityException permissionDenied(String permissionCode) {
        return new CalendarSecurityException(403, "ACD7_FORBIDDEN",
                "Missing or denied permission: " + permissionCode);
    }

    public static CalendarSecurityException wrongPermissionFamily(String permissionCode) {
        return new CalendarSecurityException(403, "ACD7_WRONG_PERMISSION_FAMILY",
                "Permission key rejected for this calendar resource family: " + permissionCode);
    }

    public static CalendarSecurityException wrongResourceType(String attempted) {
        return new CalendarSecurityException(403, "ACD7_WRONG_RESOURCE_TYPE",
                "Resource type rejected for this calendar operation: " + attempted);
    }
}