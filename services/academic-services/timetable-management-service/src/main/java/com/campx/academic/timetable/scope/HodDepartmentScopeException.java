package com.campx.academic.timetable.scope;

/**
 * Fail-closed HOD department scope errors for timetable authorization.
 */
public class HodDepartmentScopeException extends RuntimeException {

    private final String errorCode;
    private final int httpStatus;

    public HodDepartmentScopeException(String errorCode, String message) {
        this(errorCode, 403, message);
    }

    public HodDepartmentScopeException(String errorCode, int httpStatus, String message) {
        super(message);
        this.errorCode = errorCode != null ? errorCode : "ACD_TIMETABLE_HOD_SCOPE_DENIED";
        this.httpStatus = httpStatus > 0 ? httpStatus : 403;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
