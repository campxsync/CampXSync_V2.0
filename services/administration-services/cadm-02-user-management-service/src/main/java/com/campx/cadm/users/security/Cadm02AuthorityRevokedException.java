package com.campx.cadm.users.security;

/**
 * US-032 — manage key present for the actor class but withdrawn at mutation time
 * (or simulated via DEV {@code fault=revoked}).
 */
public class Cadm02AuthorityRevokedException extends Cadm02PermissionDeniedException {
    public static final String ERROR_CODE = "CADM02_AUTHORITY_REVOKED";

    public Cadm02AuthorityRevokedException(String permissionCode) {
        super(permissionCode);
    }

    @Override
    public String getErrorCode() {
        return ERROR_CODE;
    }

    public String getSafeDetail() {
        return Cadm02DevFaults.COPY_REVOKED;
    }
}
