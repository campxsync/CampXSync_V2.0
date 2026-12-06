package com.campx.cadm.directory.assignment;

/**
 * Fail-closed HOD assignment resolution errors for CADM-04 consumers.
 */
public class HodAssignmentException extends RuntimeException {

    private final HodDepartmentAssignment.Resolution resolution;
    private final String errorCode;
    private final int httpStatus;

    public HodAssignmentException(HodDepartmentAssignment.Resolution resolution) {
        super(messageFor(resolution));
        this.resolution = resolution == null ? HodDepartmentAssignment.Resolution.MISSING : resolution;
        this.errorCode = codeFor(this.resolution);
        this.httpStatus = 403;
    }

    public HodDepartmentAssignment.Resolution getResolution() {
        return resolution;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    private static String codeFor(HodDepartmentAssignment.Resolution resolution) {
        switch (resolution) {
            case INACTIVE:
                return "CADM04_HOD_SCOPE_INACTIVE";
            case AMBIGUOUS:
                return "CADM04_HOD_SCOPE_AMBIGUOUS";
            case MISSING:
            default:
                return "CADM04_HOD_SCOPE_MISSING";
        }
    }

    private static String messageFor(HodDepartmentAssignment.Resolution resolution) {
        switch (resolution) {
            case INACTIVE:
                return "Head of Department assignment is inactive. Access fails closed.";
            case AMBIGUOUS:
                return "Head of Department assignment is ambiguous. Access fails closed.";
            case MISSING:
            default:
                return "Head of Department assignment could not be resolved. Access fails closed.";
        }
    }
}
