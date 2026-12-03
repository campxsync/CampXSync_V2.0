package com.campx.cadm.directory.security;

public class Cadm04PermissionDeniedException extends RuntimeException {
    private final String permissionCode;

    public Cadm04PermissionDeniedException(String permissionCode) {
        super("Permission denied: " + permissionCode);
        this.permissionCode = permissionCode;
    }

    public String getPermissionCode() {
        return permissionCode;
    }
}
