package com.campx.cadm.access.security;

public class Cadm03PermissionDeniedException extends RuntimeException {
    public static final String ERROR_CODE = "CADM03_FORBIDDEN";

    private final String permissionCode;

    public Cadm03PermissionDeniedException(String permissionCode) {
        super("Missing required permission " + permissionCode);
        this.permissionCode = permissionCode;
    }

    public String getPermissionCode() {
        return permissionCode;
    }

    public String getErrorCode() {
        return ERROR_CODE;
    }
}