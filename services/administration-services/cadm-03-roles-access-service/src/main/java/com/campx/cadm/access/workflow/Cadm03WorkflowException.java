package com.campx.cadm.access.workflow;

public class Cadm03WorkflowException extends RuntimeException {
    private final String errorCode;
    private final int httpStatus;

    public Cadm03WorkflowException(String errorCode, String message, int httpStatus) {
        super(message);
        this.errorCode = errorCode;
        this.httpStatus = httpStatus;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}