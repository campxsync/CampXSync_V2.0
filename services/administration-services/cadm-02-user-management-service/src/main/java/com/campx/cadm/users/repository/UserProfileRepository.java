package com.campx.cadm.users.repository;

import com.campx.cadm.users.model.UserProfileRecord;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

public interface UserProfileRepository {

    List<UserProfileRecord> listByCollege(Connection conn, UUID tenantId, UUID collegeId) throws SQLException;

    UserProfileRecord findById(Connection conn, UUID tenantId, UUID collegeId, UUID profileId) throws SQLException;

    UserProfileRecord findByEmail(Connection conn, UUID tenantId, UUID collegeId, String email) throws SQLException;

    /**
     * Boolean-only uniqueness probe across all colleges/tenants (US-021).
     * Must never expose college_id, tenant_id, or profile identity to callers.
     */
    boolean emailExistsAnywhere(Connection conn, String email) throws SQLException;

    /**
     * Inserts a college-scoped invite profile (no roles, no credentials).
     * Intended category is stored only in {@code preferences} (OWNER-OPEN column).
     */
    UserProfileRecord insertInviteProfile(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID profileId,
            String email,
            String fullName,
            String intendedCategory,
            UUID createdBy) throws SQLException;

    /**
     * Updates permitted display fields with optimistic {@code row_version} check.
     * Always scoped by tenant + college; never writes credential fields.
     */
    UserProfileRecord updateDisplayFields(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID profileId,
            String fullName,
            String username,
            int expectedVersion,
            UUID updatedBy) throws SQLException;

    /**
     * Updates account status only (US-023 / US-024). Tenant + college scoped; no credentials.
     * Status values: {@code ACTIVE} or {@code INACTIVE}.
     */
    UserProfileRecord updateAccountStatus(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID profileId,
            String status,
            UUID updatedBy) throws SQLException;
}
