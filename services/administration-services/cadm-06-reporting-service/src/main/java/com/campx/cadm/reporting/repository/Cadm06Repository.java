package com.campx.cadm.reporting.repository;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Metadata-only persistence contract for {@code cadm06.college_report_settings}
 * and {@code cadm06.report_run_history} (D-01). Never stores result rows or payloads.
 */
public interface Cadm06Repository {

    UUID insertRunStarted(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID departmentId,
            String reportCode,
            String definitionVersion,
            UUID actorUserId,
            String actorRole,
            String scopeType,
            String correlationId) throws SQLException;

    void updateRunOutcome(
            Connection conn,
            UUID runId,
            String runState,
            String sourceStatus,
            Integer rowCount,
            long durationMs,
            String errorCode) throws SQLException;

    List<Map<String, Object>> listRunHistory(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID ownActorUserIdOrNull,
            boolean departmentScopedOnly,
            String reportCodeFilter,
            String runStateFilter,
            int limit,
            int offset) throws SQLException;

    List<Map<String, Object>> listCollegeSettings(
            Connection conn,
            UUID tenantId,
            UUID collegeId) throws SQLException;

    void upsertCollegeSetting(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            String reportCode,
            boolean enabled,
            int cardPosition,
            UUID updatedByUserId) throws SQLException;

    void resetArrangement(
            Connection conn,
            UUID tenantId,
            UUID collegeId,
            UUID updatedByUserId) throws SQLException;
}
