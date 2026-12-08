package com.campx.cadm.auditcompliance.security;

public class Cadm07PermissionDeniedException extends RuntimeException {
    private final String permissionCode;

    public Cadm07PermissionDeniedException(String permissionCode) {
        super("Permission denied: " + permissionCode);
        this.permissionCode = permissionCode;
    }

    public String getPermissionCode() {
        return permissionCode;
    }
}