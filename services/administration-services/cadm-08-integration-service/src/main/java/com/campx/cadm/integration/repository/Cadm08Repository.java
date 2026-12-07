package com.campx.cadm.integration.repository;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Metadata-only persistence for SWITCH-OFF operation history (CADM-08 CO-17).
 * Never stores payloads, secrets, or destination business records.
 */
public interface Cadm08Repository {

    boolean hasPermission(Connection conn, String permissionCode) throws SQLException;

    void insertOperationHistory(
            Connection conn,
            UUID operationId,
            UUID tenantId,
            UUID collegeId,
            UUID actorUserId,
            String actorRole,
            String operationKind,
            String contractCode,
            String outcome,
            String correlationId,
            String errorCode) throws SQLException;

    List<Map<String, Object>> listOperationHistory(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID ownActorUserIdOrNull,
            int limit,
            int offset) throws SQLException;
}
