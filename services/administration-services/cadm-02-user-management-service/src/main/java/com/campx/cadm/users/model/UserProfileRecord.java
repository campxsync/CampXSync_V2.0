package com.campx.cadm.users.model;

import java.util.UUID;

/**
 * Safe application-profile projection for CADM-02.
 * Never carries credentials, tokens or invitation secrets.
 */
public final class UserProfileRecord {
    public final UUID id;
    public final UUID tenantId;
    public final UUID collegeId;
    public final UUID departmentId;
    public final UUID personId;
    public final String email;
    public final String fullName;
    public final String username;
    public final String status;
    public final int rowVersion;

    public UserProfileRecord(
            UUID id,
            UUID tenantId,
            UUID collegeId,
            UUID departmentId,
            UUID personId,
            String email,
            String fullName,
            String username,
            String status,
            int rowVersion) {
        this.id = id;
        this.tenantId = tenantId;
        this.collegeId = collegeId;
        this.departmentId = departmentId;
        this.personId = personId;
        this.email = email;
        this.fullName = fullName;
        this.username = username;
        this.status = status;
        this.rowVersion = rowVersion;
    }
}
