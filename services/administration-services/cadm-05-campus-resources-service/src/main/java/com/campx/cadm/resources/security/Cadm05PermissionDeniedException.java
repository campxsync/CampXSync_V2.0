package com.campx.cadm.resources.security;

public class Cadm05PermissionDeniedException extends RuntimeException {
    private final String permissionCode;

    public Cadm05PermissionDeniedException(String permissionCode) {
        super("Permission denied: " + permissionCode);
        this.permissionCode = permissionCode;
    }

    public String getPermissionCode() {
        return permissionCode;
    }
}
