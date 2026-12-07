package com.campx.cadm.integration.security;

public class Cadm08PermissionDeniedException extends RuntimeException {
    private final String permissionCode;

    public Cadm08PermissionDeniedException(String permissionCode) {
        super("Permission denied for Integration & Data Sync action.");
        this.permissionCode = permissionCode;
    }

    public Cadm08PermissionDeniedException(String permissionCode, String message) {
        super(message == null ? "Permission denied for Integration & Data Sync action." : message);
        this.permissionCode = permissionCode;
    }

    public String getPermissionCode() {
        return permissionCode;
    }
}
