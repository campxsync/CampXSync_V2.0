package com.campx.cadm.reporting.security;

public class Cadm06PermissionDeniedException extends RuntimeException {
    private final String permissionCode;

    public Cadm06PermissionDeniedException(String permissionCode) {
        super("Permission denied: " + permissionCode);
        this.permissionCode = permissionCode;
    }

    public String getPermissionCode() {
        return permissionCode;
    }
}
