package com.campx.cadm.users.security;

public class Cadm02PermissionDeniedException extends RuntimeException {
    public static final String ERROR_CODE = "CADM02_FORBIDDEN";

    private final String permissionCode;

    public Cadm02PermissionDeniedException(String permissionCode) {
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
