package com.campx.cadm.users.repository;

import com.campx.cadm.users.model.UserProfileRecord;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

public interface UserProfileRepository {

    List<UserProfileRecord> listByCollege(Connection conn, UUID tenantId, UUID collegeId) throws SQLException;

    UserProfileRecord findById(Connection conn, UUID tenantId, UUID collegeId, UUID profileId) throws SQLException;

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
}
