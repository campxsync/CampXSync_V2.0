package com.campx.cadm.resources.adapter;

public class SourceAdapterException extends RuntimeException {
    private final String errorCode;
    private final int httpStatus;

    public SourceAdapterException(String errorCode, int httpStatus, String message) {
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
