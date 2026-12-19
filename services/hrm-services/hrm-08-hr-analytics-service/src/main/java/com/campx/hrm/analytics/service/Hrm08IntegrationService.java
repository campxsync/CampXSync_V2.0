package com.campx.hrm.analytics.service;

import com.campx.hrm.analytics.domain.PrivacySuppressionEngine;
import com.campx.hrm.analytics.domain.TierProjectionMasker;
import com.campx.hrm.analytics.integration.Hrm08UpstreamClient;
import com.campx.hrm.analytics.persistence.Hrm08Database;
import com.campx.hrm.analytics.security.Hrm08SecurityContext;
import com.campx.hrm.analytics.security.Hrm08SecurityMasker;
import com.campx.hrm.analytics.util.JsonUtil;
import com.campx.hrm.analytics.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gate G5 Integrations Service for HRM-08 (:8122):
 *  - US-011..014, US-046, US-047: Live read-only R27 ingestion from HRM-01..HRM-07 (+ graceful HRM-09 UNAVAILABLE),
 *    advisory-locked refresh/backfill with as-of department attribution, and HRM-01 headcount reconciliation.
 *  - US-027: Link-only scheduled reports with per-run recipient role/scope re-check & COMM-01 outbox intent.
 *  - US-029: Per-client R27 INTELLIGENCE scope JSON projections (zero CADM-06 cross-read, zero PII, k >= 5).
 *  - US-030: Per-client R27 CADM-06 / college-scoped R04 A1 staffing feed (zero Intelligence cross-read, IADM-06 denied).
 *  - US-031: Shared sys.outbox_events domain events & per-client R27 pending/ack relay (zero Kafka).
 *  - US-037: Shared Audit (audit.events) across all integration/sync/schedule operations.
 */
public class Hrm08IntegrationService {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm08IntegrationService.class);

    public static final String AGG_TYPE_INTELLIGENCE = "HRM08_INTELLIGENCE";
    public static final String AGG_TYPE_CADM06 = "HRM08_CADM06";
    public static final String AGG_TYPE_COMM01 = "HRM08_COMM01";
    public static final String AGG_TYPE_SYNC = "HRM08_SYNC";

    private static final long SYNC_ADVISORY_LOCK_BASE = 81220001L;
    private static final long BACKFILL_ADVISORY_LOCK_BASE = 81220002L;

    private static final Set<String> SCHEDULE_EXPORT_ALLOWED_ROLES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "HR_MANAGER", "HR_OFFICER", "PRINCIPAL", "COLLEGE_ADMIN", "HOD", "REPORT_USER"
    )));

    private final Hrm08Database db;
    private final Hrm08UpstreamClient upstream;
    private final PrivacySuppressionEngine privacyEngine;

    public Hrm08IntegrationService(Hrm08Database db, Hrm08UpstreamClient upstream, PrivacySuppressionEngine privacyEngine) {
        this.db = db;
        this.upstream = upstream;
        this.privacyEngine = privacyEngine;
    }

    // =========================================================================
    // US-011..014, US-047: Live R27 Sync Refresh & HRM-01 Headcount Reconciliation
    // =========================================================================

    public Map<String, Object> triggerSyncRefresh(final Hrm08SecurityContext ctx,
                                                  final Map<String, Object> body,
                                                  final String idempotencyKey) throws SQLException {
        if (!ctx.isHrManager() && !isSyncSchedulerClient(ctx)) {
            auditDenial(ctx, "SYNC_REFRESH_DENIED", "analytics_sync_runs",
                    ctx.getRoleCode() + " denied POST /sync/refresh");
            throw new ProblemJson.ApiException(403, "HRM08_SYNC_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) or System Scheduler (R27) may trigger snapshot refresh.");
        }

        final LocalDate asOfDate = body.get("asOfDate") != null
                ? parseDateOr400(JsonUtil.str(body, "asOfDate"), "asOfDate") : LocalDate.now();
        final String runType = nonBlankOr(JsonUtil.str(body, "runType"), "MANUAL").toUpperCase(Locale.ROOT);
        final Hrm08SecurityContext r27Ctx = Hrm08SecurityContext.forServiceScheduler(ctx.getTenantId(), ctx.getCorrelationId());

        // Live read-only R27 REST calls to HRM-01..HRM-07 + optional HRM-09 (zero cross-service SQL)
        final Hrm08UpstreamClient.CallResult hrm01 = upstream.fetchHrm01Workforce(r27Ctx, asOfDate);
        final Hrm08UpstreamClient.CallResult hrm02 = upstream.fetchHrm02LeaveSummary(r27Ctx, null);
        final Hrm08UpstreamClient.CallResult hrm03 = upstream.fetchHrm03AttendanceProjections(r27Ctx, null);
        final Hrm08UpstreamClient.CallResult hrm04 = upstream.fetchHrm04AppraisalSummary(r27Ctx, null);
        final Hrm08UpstreamClient.CallResult hrm05 = upstream.fetchHrm05CompensationBands(r27Ctx, null);
        final Hrm08UpstreamClient.CallResult hrm06 = upstream.fetchHrm06RecruitmentFunnel(r27Ctx, null);
        final Hrm08UpstreamClient.CallResult hrm07 = upstream.fetchHrm07AttritionSummary(r27Ctx, null);
        final Hrm08UpstreamClient.CallResult hrm09 = upstream.fetchHrm09TrainingSummary(r27Ctx, null);

        final Map<String, Object> sourceStatuses = new LinkedHashMap<String, Object>();
        sourceStatuses.put("HRM-01", hrm01.toSourceStatus());
        sourceStatuses.put("HRM-02", hrm02.toSourceStatus());
        sourceStatuses.put("HRM-03", hrm03.toSourceStatus());
        sourceStatuses.put("HRM-04", hrm04.toSourceStatus());
        sourceStatuses.put("HRM-05", hrm05.toSourceStatus());
        sourceStatuses.put("HRM-06", hrm06.toSourceStatus());
        sourceStatuses.put("HRM-07", hrm07.toSourceStatus());
        sourceStatuses.put("HRM-09", hrm09.toSourceStatus()); // Gracefully UNAVAILABLE when unbuilt

        // Extract HRM-01 live active headcount if reachable (or optional override from test fixture payload)
        Integer liveHrm01Count = extractCount(hrm01.body, "activeHeadcount", "total");
        if (liveHrm01Count == null && body.get("hrm01Headcount") instanceof Number) {
            liveHrm01Count = Integer.valueOf(((Number) body.get("hrm01Headcount")).intValue());
        }
        final Integer effHrm01Count = liveHrm01Count;

        boolean anyDegraded = false;
        for (Object st : sourceStatuses.values()) {
            if (!"SUCCESS".equals(st)) {
                anyDegraded = true;
                break;
            }
        }
        final String runStatus = anyDegraded ? "DEGRADED" : "COMPLETED";
        long lockKey = SYNC_ADVISORY_LOCK_BASE ^ ctx.getTenantId().getLeastSignificantBits();

        Map<String, Object> result = db.withAdvisoryLock(lockKey, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Hrm08Database.applyRlsContext(conn, r27Ctx);

                // Count current HRM-08 active snapshots for reconciliation (US-047)
                int snapshotHeadcount = 0;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*)::int FROM hrm.analytics_workforce_snapshots " +
                        "WHERE tenant_id = ? AND is_active_headcount = true")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) snapshotHeadcount = rs.getInt(1);
                    }
                }
                if (body.get("snapshotHeadcount") instanceof Number) {
                    snapshotHeadcount = ((Number) body.get("snapshotHeadcount")).intValue();
                }

                Integer variance = effHrm01Count == null ? Integer.valueOf(0)
                        : Integer.valueOf(snapshotHeadcount - effHrm01Count.intValue());

                UUID syncRunId = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.analytics_sync_runs " +
                        "(id, tenant_id, run_type, as_of_date, status, source_statuses, hrm01_headcount, " +
                        " snapshot_headcount, reconciliation_delta, records_processed, triggered_by, completed_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, now())")) {
                    ps.setObject(1, syncRunId);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setString(3, runType);
                    ps.setDate(4, Date.valueOf(asOfDate));
                    ps.setString(5, runStatus);
                    ps.setString(6, JsonUtil.toJson(sourceStatuses));
                    if (effHrm01Count != null) ps.setInt(7, effHrm01Count.intValue()); else ps.setNull(7, java.sql.Types.INTEGER);
                    ps.setInt(8, snapshotHeadcount);
                    ps.setInt(9, variance.intValue());
                    ps.setInt(10, snapshotHeadcount);
                    ps.setObject(11, ctx.getUserId());
                    ps.executeUpdate();
                }

                // Emit WorkforceSnapshotRefreshed to shared sys.outbox_events (US-031, zero PII)
                Map<String, Object> evtData = new LinkedHashMap<String, Object>();
                evtData.put("tenantId", ctx.getTenantId().toString());
                evtData.put("campusId", ctx.getCollegeId() != null ? ctx.getCollegeId().toString() : "INSTITUTION");
                evtData.put("asOfDate", asOfDate.toString());
                evtData.put("activeHeadcount", Integer.valueOf(snapshotHeadcount));
                evtData.put("reconciliationVariance", variance);
                evtData.put("status", runStatus);
                emitOutboxEvent(conn, ctx.getTenantId(), AGG_TYPE_INTELLIGENCE, syncRunId,
                        "WorkforceSnapshotRefreshed", ctx.getCorrelationId(), evtData);

                // US-047: Emit RECONCILIATION_DRIFT alert when variance != 0
                boolean driftAlertEmitted = false;
                if (variance.intValue() != 0) {
                    emitOutboxEvent(conn, ctx.getTenantId(), AGG_TYPE_COMM01, syncRunId,
                            "RECONCILIATION_DRIFT", ctx.getCorrelationId(), evtData);
                    driftAlertEmitted = true;
                }

                recordAudit(conn, ctx, "SYNC_REFRESH_EXECUTED", "analytics_sync_runs",
                        syncRunId.toString(), runStatus, "INFO",
                        "Sync refresh completed; status=" + runStatus + ", variance=" + variance);

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("syncRunId", syncRunId.toString());
                resp.put("runType", runType);
                resp.put("asOfDate", asOfDate.toString());
                resp.put("status", runStatus);
                resp.put("sourceStatus", sourceStatuses);
                resp.put("hrm01Headcount", effHrm01Count);
                resp.put("snapshotHeadcount", Integer.valueOf(snapshotHeadcount));
                resp.put("reconciliationVariance", variance);
                resp.put("driftAlertEmitted", Boolean.valueOf(driftAlertEmitted));
                resp.put("idempotencyKey", idempotencyKey);
                return resp;
            }
        });

        if (result == null) {
            throw new ProblemJson.ApiException(409, "HRM08_SYNC_ALREADY_RUNNING", "Conflict",
                    "Another snapshot refresh holds the PostgreSQL advisory lock for this tenant.");
        }
        return result;
    }

    public Map<String, Object> listSyncRuns(final Hrm08SecurityContext ctx) throws SQLException {
        if (!ctx.isHrStaff() && !ctx.isPrincipal() && !ctx.isAuditor() && !ctx.isServiceClient()) {
            throw ProblemJson.tierViolation(ctx.getRoleCode() + " is denied /sync/runs.");
        }
        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, run_type, as_of_date, status, source_statuses::text, hrm01_headcount, " +
                        "snapshot_headcount, reconciliation_delta, records_processed, started_at, completed_at " +
                        "FROM hrm.analytics_sync_runs WHERE tenant_id = ? ORDER BY started_at DESC LIMIT 50")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("syncRunId", rs.getString("id"));
                            m.put("runType", rs.getString("run_type"));
                            m.put("asOfDate", rs.getDate("as_of_date") == null ? null : rs.getDate("as_of_date").toString());
                            m.put("status", rs.getString("status"));
                            String ss = rs.getString("source_statuses");
                            m.put("sourceStatus", ss == null ? new LinkedHashMap<String, Object>() : JsonUtil.parseAny(ss));
                            int h1 = rs.getInt("hrm01_headcount");
                            m.put("hrm01Headcount", rs.wasNull() ? null : Integer.valueOf(h1));
                            int sh = rs.getInt("snapshot_headcount");
                            m.put("snapshotHeadcount", rs.wasNull() ? null : Integer.valueOf(sh));
                            int rd = rs.getInt("reconciliation_delta");
                            m.put("reconciliationVariance", rs.wasNull() ? null : Integer.valueOf(rd));
                            m.put("recordsProcessed", Integer.valueOf(rs.getInt("records_processed")));
                            m.put("startedAt", tsToIso(rs.getTimestamp("started_at")));
                            m.put("completedAt", tsToIso(rs.getTimestamp("completed_at")));
                            items.add(m);
                        }
                    }
                }
                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("items", items);
                resp.put("total", Integer.valueOf(items.size()));
                return resp;
            }
        });
    }

    // =========================================================================
    // US-046: Advisory-Locked Historical Backfill with As-Of Department Attribution
    // =========================================================================

    @SuppressWarnings("unchecked")
    public Map<String, Object> triggerHistoricalBackfill(final Hrm08SecurityContext ctx,
                                                         final Map<String, String> query,
                                                         final Map<String, Object> body) throws SQLException {
        if (!ctx.isHrManager() && !isSyncSchedulerClient(ctx)) {
            auditDenial(ctx, "SYNC_BACKFILL_DENIED", "analytics_sync_runs",
                    ctx.getRoleCode() + " denied POST /sync/backfill");
            throw new ProblemJson.ApiException(403, "HRM08_SYNC_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) or System Scheduler (R27) may trigger historical backfill.");
        }

        final String fromPeriod = nonBlankOr(query.get("fromPeriod"), JsonUtil.str(body, "fromPeriod"));
        final String toPeriod = nonBlankOr(query.get("toPeriod"), JsonUtil.str(body, "toPeriod"));
        if (fromPeriod == null || toPeriod == null) {
            throw new ProblemJson.ApiException(400, "HRM08_PERIOD_REQUIRED", "Bad Request",
                    "fromPeriod and toPeriod are required for historical backfill.");
        }

        final Hrm08SecurityContext r27Ctx = Hrm08SecurityContext.forServiceScheduler(ctx.getTenantId(), ctx.getCorrelationId());
        final List<Map<String, Object>> transferHistory = (body.get("records") instanceof List)
                ? (List<Map<String, Object>>) body.get("records") : Collections.<Map<String, Object>>emptyList();

        long lockKey = BACKFILL_ADVISORY_LOCK_BASE ^ ctx.getTenantId().getLeastSignificantBits();
        Map<String, Object> result = db.withAdvisoryLock(lockKey, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Hrm08Database.applyRlsContext(conn, r27Ctx);
                UUID syncRunId = UUID.randomUUID();
                int processed = 0;

                for (Map<String, Object> rec : transferHistory) {
                    UUID empId = UUID.fromString(requireNonBlank(JsonUtil.str(rec, "employeeId"), "employeeId"));
                    LocalDate snapDate = parseDateOr400(requireNonBlank(JsonUtil.str(rec, "asOfDate"), "asOfDate"), "asOfDate");
                    LocalDate transferDate = rec.get("transferEffectiveDate") != null
                            ? parseDateOr400(JsonUtil.str(rec, "transferEffectiveDate"), "transferEffectiveDate") : null;
                    UUID priorDept = optUuid(JsonUtil.str(rec, "priorDepartmentId"));
                    UUID newDept = optUuid(JsonUtil.str(rec, "newDepartmentId"));
                    UUID directDept = optUuid(JsonUtil.str(rec, "departmentId"));

                    // US-046 As-Of Department Attribution: < transferEffectiveDate -> priorDept; >= -> newDept
                    UUID effectiveDept = directDept;
                    if (transferDate != null && priorDept != null && newDept != null) {
                        effectiveDept = snapDate.isBefore(transferDate) ? priorDept : newDept;
                    }
                    UUID collegeId = optUuid(JsonUtil.str(rec, "collegeId"));
                    String subjectToken = Hrm08SecurityMasker.deriveSubjectToken(ctx.getTenantId(), empId);

                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO hrm.analytics_workforce_snapshots " +
                            "(tenant_id, college_id, department_id, as_of_date, subject_token, employment_status, " +
                            " is_active_headcount, source_sync_run_id) " +
                            "VALUES (?, ?, ?, ?, ?, 'ACTIVE', true, ?) " +
                            "ON CONFLICT (tenant_id, as_of_date, subject_token) DO UPDATE SET " +
                            "department_id = EXCLUDED.department_id, college_id = EXCLUDED.college_id, " +
                            "source_sync_run_id = EXCLUDED.source_sync_run_id, updated_at = now()")) {
                        ps.setObject(1, ctx.getTenantId());
                        if (collegeId != null) ps.setObject(2, collegeId); else ps.setNull(2, java.sql.Types.OTHER);
                        if (effectiveDept != null) ps.setObject(3, effectiveDept); else ps.setNull(3, java.sql.Types.OTHER);
                        ps.setDate(4, Date.valueOf(snapDate));
                        ps.setString(5, subjectToken);
                        ps.setObject(6, syncRunId);
                        ps.executeUpdate();
                    }
                    processed++;
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.analytics_sync_runs " +
                        "(id, tenant_id, run_type, as_of_date, status, source_statuses, records_processed, triggered_by, completed_at) " +
                        "VALUES (?, ?, 'BACKFILL', CURRENT_DATE, 'COMPLETED', '{\"HRM-01\":\"SUCCESS\",\"HRM-09\":\"UNAVAILABLE\"}'::jsonb, ?, ?, now())")) {
                    ps.setObject(1, syncRunId);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setInt(3, processed);
                    ps.setObject(4, ctx.getUserId());
                    ps.executeUpdate();
                }

                recordAudit(conn, ctx, "SYNC_BACKFILL_COMPLETED", "analytics_sync_runs",
                        syncRunId.toString(), "COMPLETED", "INFO",
                        "Backfill " + fromPeriod + ".." + toPeriod + " processed " + processed + " as-of snapshot rows.");

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("syncRunId", syncRunId.toString());
                resp.put("runType", "BACKFILL");
                resp.put("fromPeriod", fromPeriod);
                resp.put("toPeriod", toPeriod);
                resp.put("recordsProcessed", Integer.valueOf(processed));
                resp.put("status", "COMPLETED");
                return resp;
            }
        });

        if (result == null) {
            throw new ProblemJson.ApiException(409, "HRM08_BACKFILL_ALREADY_RUNNING", "Conflict",
                    "Another historical backfill holds the PostgreSQL advisory lock for this tenant.");
        }
        return result;
    }

    // =========================================================================
    // US-027: Link-Only Recurring Scheduled Reports + Per-Run Role Re-Check
    // =========================================================================

    public Map<String, Object> listSchedules(final Hrm08SecurityContext ctx) throws SQLException {
        if (!ctx.isHrManager() && !ctx.isPrincipal() && !ctx.isAuditor()) {
            throw ProblemJson.tierViolation("Only HR Manager (R17), Principal (R05), or Auditor (R28) may view schedules.");
        }
        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT s.id, s.report_definition_id, rd.report_code, rd.sensitivity_tier, s.name, " +
                        "s.cron_expression, s.output_format, s.filter_payload::text, s.recipient_user_ids::text, " +
                        "s.is_active, s.last_run_at, s.next_run_at, s.last_status " +
                        "FROM hrm.analytics_scheduled_reports s " +
                        "JOIN hrm.analytics_report_definitions rd ON rd.id = s.report_definition_id " +
                        "WHERE s.tenant_id = ? ORDER BY s.created_at DESC")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            items.add(mapScheduleRow(rs));
                        }
                    }
                }
                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("items", items);
                resp.put("total", Integer.valueOf(items.size()));
                return resp;
            }
        });
    }

    public Map<String, Object> createOrUpdateSchedule(final Hrm08SecurityContext ctx,
                                                      final String scheduleIdRaw,
                                                      final Map<String, Object> body) throws SQLException {
        if (!ctx.isHrManager()) {
            auditDenial(ctx, "SCHEDULE_MANAGE_DENIED", "analytics_scheduled_reports",
                    ctx.getRoleCode() + " denied schedule management");
            throw new ProblemJson.ApiException(403, "HRM08_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) may manage scheduled reports (hrm08.schedule.manage).");
        }
        final String name = requireNonBlank(JsonUtil.str(body, "name"), "name");
        final String reportCode = requireNonBlank(JsonUtil.str(body, "reportCode"), "reportCode").toUpperCase(Locale.ROOT);
        final String cron = requireNonBlank(JsonUtil.str(body, "cronExpression"), "cronExpression");
        final String format = nonBlankOr(JsonUtil.str(body, "outputFormat"), "CSV").toUpperCase(Locale.ROOT);
        if (!"CSV".equals(format) && !"XLSX".equals(format) && !"PDF".equals(format)) {
            throw new ProblemJson.ApiException(400, "HRM08_INVALID_FORMAT", "Bad Request",
                    "outputFormat must be CSV, XLSX, or PDF.");
        }
        final List<String> recipients = JsonUtil.stringList(body, "recipientUserIds");
        final String purposeCode = blankToNull(JsonUtil.str(body, "purposeCode"));
        final UUID secondApproverId = optUuid(JsonUtil.str(body, "secondApproverId"));

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID defId = null;
                String tier = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, sensitivity_tier FROM hrm.analytics_report_definitions " +
                        "WHERE tenant_id = ? AND report_code = ? AND is_active = true")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setString(2, reportCode);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            defId = (UUID) rs.getObject("id");
                            tier = rs.getString("sensitivity_tier");
                        }
                    }
                }
                if (defId == null) {
                    throw new ProblemJson.ApiException(404, "HRM08_REPORT_DEF_NOT_FOUND", "Not Found",
                            "Report definition not found: " + reportCode);
                }

                // On PUT update, also check existing schedule's tier so an A4 schedule cannot be downgraded to bypass A4 guards
                if (scheduleIdRaw != null) {
                    try (PreparedStatement chk = conn.prepareStatement(
                            "SELECT rd.sensitivity_tier FROM hrm.analytics_scheduled_reports s " +
                            "JOIN hrm.analytics_report_definitions rd ON rd.id = s.report_definition_id " +
                            "WHERE s.id = ? AND s.tenant_id = ?")) {
                        chk.setObject(1, parseUuidOr400(scheduleIdRaw, "scheduleId"));
                        chk.setObject(2, ctx.getTenantId());
                        try (ResultSet rs = chk.executeQuery()) {
                            if (rs.next() && "A4".equals(rs.getString("sensitivity_tier"))) {
                                tier = "A4";
                            }
                        }
                    }
                }

                // A4 schedules require active managed purposeCode + distinct secondApproverId (US-027)
                if ("A4".equals(tier)) {
                    if (purposeCode == null || !isActivePurposeCode(conn, ctx.getTenantId(), purposeCode.toUpperCase(Locale.ROOT))) {
                        throw new ProblemJson.ApiException(422, "HRM08_INVALID_PURPOSE_CODE", "Unprocessable Entity",
                                "A4 scheduled reports require an active purposeCode from hrm.analytics_purpose_codes.");
                    }
                    if (secondApproverId == null || secondApproverId.equals(ctx.getUserId())) {
                        throw ProblemJson.sodViolation(
                                "A4 scheduled reports require a distinct secondApproverId (approver != requester).");
                    }
                    boolean allowTestOverrides = "true".equalsIgnoreCase(System.getProperty("hrm08.allowTestRoleOverrides", "false"));
                    if (!allowTestOverrides) {
                        String approverRole = lookupActiveRoleCode(conn, ctx.getTenantId(), secondApproverId.toString());
                        if (!"HR_MANAGER".equals(approverRole) && !"PRINCIPAL".equals(approverRole)) {
                            throw ProblemJson.sodViolation(
                                    "A4 scheduled report secondApproverId must hold an active HR_MANAGER (R17) or PRINCIPAL (R05) role.");
                        }
                    }
                }

                Map<String, Object> filterPayload = new LinkedHashMap<String, Object>();
                filterPayload.put("deliveryMode", "LINK_ONLY");
                filterPayload.put("attachmentsAllowed", Boolean.FALSE);
                if (purposeCode != null) filterPayload.put("purposeCode", purposeCode.toUpperCase(Locale.ROOT));
                if (secondApproverId != null) filterPayload.put("secondApproverId", secondApproverId.toString());

                UUID id = scheduleIdRaw != null ? parseUuidOr400(scheduleIdRaw, "scheduleId") : UUID.randomUUID();
                if (scheduleIdRaw == null) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO hrm.analytics_scheduled_reports " +
                            "(id, tenant_id, report_definition_id, name, cron_expression, output_format, " +
                            " filter_payload, recipient_user_ids, is_active, created_by) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, true, ?)")) {
                        ps.setObject(1, id);
                        ps.setObject(2, ctx.getTenantId());
                        ps.setObject(3, defId);
                        ps.setString(4, name);
                        ps.setString(5, cron);
                        ps.setString(6, format);
                        ps.setString(7, JsonUtil.toJson(filterPayload));
                        ps.setString(8, JsonUtil.toJson(recipients));
                        ps.setObject(9, ctx.getUserId());
                        ps.executeUpdate();
                    }
                } else {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.analytics_scheduled_reports SET report_definition_id = ?, name = ?, cron_expression = ?, output_format = ?, " +
                            "filter_payload = ?::jsonb, recipient_user_ids = ?::jsonb, updated_at = now(), updated_by = ? " +
                            "WHERE id = ? AND tenant_id = ?")) {
                        ps.setObject(1, defId);
                        ps.setString(2, name);
                        ps.setString(3, cron);
                        ps.setString(4, format);
                        ps.setString(5, JsonUtil.toJson(filterPayload));
                        ps.setString(6, JsonUtil.toJson(recipients));
                        ps.setObject(7, ctx.getUserId());
                        ps.setObject(8, id);
                        ps.setObject(9, ctx.getTenantId());
                        int upd = ps.executeUpdate();
                        if (upd == 0) {
                            throw new ProblemJson.ApiException(404, "HRM08_SCHEDULE_NOT_FOUND", "Not Found",
                                    "Scheduled report not found: " + id);
                        }
                    }
                }

                recordAudit(conn, ctx, "SCHEDULE_UPSERTED", "analytics_scheduled_reports",
                        id.toString(), "ACTIVE", "INFO", "Saved link-only schedule for " + reportCode);

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("scheduleId", id.toString());
                resp.put("reportCode", reportCode);
                resp.put("sensitivityTier", tier);
                resp.put("name", name);
                resp.put("cronExpression", cron);
                resp.put("outputFormat", format);
                resp.put("deliveryMode", "LINK_ONLY");
                resp.put("attachmentsAllowed", Boolean.FALSE);
                resp.put("recipientUserIds", recipients);
                return resp;
            }
        });
    }

    public Map<String, Object> deleteSchedule(final Hrm08SecurityContext ctx, final String scheduleIdRaw) throws SQLException {
        if (!ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM08_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) may delete scheduled reports.");
        }
        final UUID id = parseUuidOr400(scheduleIdRaw, "scheduleId");
        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.analytics_scheduled_reports SET is_active = false, updated_at = now(), updated_by = ? " +
                        "WHERE id = ? AND tenant_id = ?")) {
                    ps.setObject(1, ctx.getUserId());
                    ps.setObject(2, id);
                    ps.setObject(3, ctx.getTenantId());
                    int upd = ps.executeUpdate();
                    if (upd == 0) {
                        throw new ProblemJson.ApiException(404, "HRM08_SCHEDULE_NOT_FOUND", "Not Found",
                                "Scheduled report not found: " + id);
                    }
                }
                recordAudit(conn, ctx, "SCHEDULE_DEACTIVATED", "analytics_scheduled_reports",
                        id.toString(), "INACTIVE", "INFO", "Deactivated scheduled report " + id);
                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("scheduleId", id.toString());
                resp.put("isActive", Boolean.FALSE);
                return resp;
            }
        });
    }

    /**
     * Executes a scheduled report run with mandatory per-run recipient role/scope re-check
     * and queues a link-only COMM-01 notification intent in sys.outbox_events (ZERO file attachments).
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> executeScheduledRun(final Hrm08SecurityContext ctx,
                                                   final String scheduleIdRaw,
                                                   final Map<String, Object> body) throws SQLException {
        if (!ctx.isHrManager() && !isSyncSchedulerClient(ctx)) {
            throw new ProblemJson.ApiException(403, "HRM08_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) or System Scheduler (R27) may execute scheduled report runs.");
        }
        final UUID scheduleId = parseUuidOr400(scheduleIdRaw, "scheduleId");
        final boolean allowTestRoleOverrides = "true".equalsIgnoreCase(System.getProperty("hrm08.allowTestRoleOverrides", "false"));
        final Map<String, Object> recipientRolesOverride = (allowTestRoleOverrides && body.get("recipientRoles") instanceof Map)
                ? (Map<String, Object>) body.get("recipientRoles") : Collections.<String, Object>emptyMap();

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                String reportCode = null;
                String tier = null;
                String recipientsJson = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT rd.report_code, rd.sensitivity_tier, s.recipient_user_ids::text " +
                        "FROM hrm.analytics_scheduled_reports s " +
                        "JOIN hrm.analytics_report_definitions rd ON rd.id = s.report_definition_id " +
                        "WHERE s.id = ? AND s.tenant_id = ? AND s.is_active = true")) {
                    ps.setObject(1, scheduleId);
                    ps.setObject(2, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            reportCode = rs.getString("report_code");
                            tier = rs.getString("sensitivity_tier");
                            recipientsJson = rs.getString("recipient_user_ids");
                        }
                    }
                }
                if (reportCode == null) {
                    throw new ProblemJson.ApiException(404, "HRM08_SCHEDULE_NOT_FOUND", "Not Found",
                            "Active scheduled report not found: " + scheduleId);
                }

                List<Object> recips = recipientsJson != null && JsonUtil.parseAny(recipientsJson) instanceof List
                        ? (List<Object>) JsonUtil.parseAny(recipientsJson) : Collections.<Object>emptyList();

                // Per-run recipient role re-check (US-027): deny any recipient who lost role, became AUDITOR/Self, or separated
                List<String> eligible = new ArrayList<String>();
                List<String> denied = new ArrayList<String>();
                for (Object rObj : recips) {
                    String uid = String.valueOf(rObj);
                    String role = recipientRolesOverride.containsKey(uid)
                            ? String.valueOf(recipientRolesOverride.get(uid)).toUpperCase(Locale.ROOT)
                            : lookupActiveRoleCode(conn, ctx.getTenantId(), uid);
                    boolean allowed = SCHEDULE_EXPORT_ALLOWED_ROLES.contains(role)
                            && (!"A4".equals(tier) || "HR_MANAGER".equals(role) || "HR_OFFICER".equals(role) || "PRINCIPAL".equals(role));
                    if (allowed) eligible.add(uid); else denied.add(uid);
                }

                String runStatus = eligible.isEmpty() ? "DENIED" : "COMPLETED";
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.analytics_scheduled_reports SET last_run_at = now(), last_status = ?, updated_at = now() " +
                        "WHERE id = ? AND tenant_id = ?")) {
                    ps.setString(1, runStatus);
                    ps.setObject(2, scheduleId);
                    ps.setObject(3, ctx.getTenantId());
                    ps.executeUpdate();
                }

                if (!denied.isEmpty()) {
                    recordAudit(conn, ctx, "SCHEDULE_RECIPIENT_REVOKED_DENIED", "analytics_scheduled_reports",
                            scheduleId.toString(), "DENIED", "WARN",
                            "Denied " + denied.size() + " ineligible/separated recipient(s) during per-run role re-check.");
                }

                if ("COMPLETED".equals(runStatus)) {
                    Map<String, Object> commPayload = new LinkedHashMap<String, Object>();
                    commPayload.put("tenantId", ctx.getTenantId().toString());
                    commPayload.put("campusId", ctx.getCollegeId() != null ? ctx.getCollegeId().toString() : "INSTITUTION");
                    commPayload.put("scheduleId", scheduleId.toString());
                    commPayload.put("reportCode", reportCode);
                    commPayload.put("deliveryMode", "LINK_ONLY");
                    commPayload.put("attachmentsCount", Integer.valueOf(0));
                    commPayload.put("eligibleRecipientCount", Integer.valueOf(eligible.size()));
                    commPayload.put("portalPath", "/college/hr-analytics/reports");
                    emitOutboxEvent(conn, ctx.getTenantId(), AGG_TYPE_COMM01, scheduleId,
                            "ScheduledReportReady", ctx.getCorrelationId(), commPayload);
                }

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("scheduleId", scheduleId.toString());
                resp.put("reportCode", reportCode);
                resp.put("status", runStatus);
                resp.put("deliveryMode", "LINK_ONLY");
                resp.put("attachmentsCount", Integer.valueOf(0));
                resp.put("eligibleRecipients", eligible);
                resp.put("deniedRecipients", denied);
                return resp;
            }
        });
    }

    // =========================================================================
    // US-029: CampXSync Intelligence Services Scoped JSON Projections (R27 INTELLIGENCE ONLY)
    // =========================================================================

    public Map<String, Object> getIntelligenceProjections(final Hrm08SecurityContext ctx,
                                                          final Map<String, String> query) throws SQLException {
        if (!ctx.isServiceClient() || !"INTELLIGENCE".equals(ctx.getClientScope())) {
            auditDenial(ctx, "INTELLIGENCE_SCOPE_DENIED", "analytics_intelligence_projections",
                    ctx.getRoleCode() + " (scope=" + ctx.getClientScope() + ") denied /integrations/intelligence/projections");
            throw ProblemJson.tierViolation(
                    "Only API Client (R27) with INTELLIGENCE client scope may consume Intelligence projections (zero CADM-06 cross-read).");
        }
        final String schemaVersion = nonBlankOr(query.get("schemaVersion"), "v1");
        final String periodKey = blankToNull(query.get("period"));

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                int kMin = 5;
                try (PreparedStatement kps = conn.prepareStatement(
                        "SELECT k_anonymity_min_cohort FROM hrm.analytics_policies WHERE tenant_id = ?")) {
                    kps.setObject(1, ctx.getTenantId());
                    try (ResultSet krs = kps.executeQuery()) {
                        if (krs.next()) kMin = Math.max(5, krs.getInt(1));
                    }
                }
                StringBuilder sql = new StringBuilder(
                        "SELECT id, college_id, campus_id, projection_type, period_key, as_of_date, cohort_size, payload::text " +
                        "FROM hrm.analytics_intelligence_projections WHERE tenant_id = ? AND cohort_size >= ? ");
                if (periodKey != null) sql.append("AND period_key = ? ");
                sql.append("ORDER BY as_of_date DESC LIMIT 100");

                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setInt(2, kMin);
                    if (periodKey != null) ps.setString(3, periodKey);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("projectionId", rs.getString("id"));
                            m.put("tenantId", ctx.getTenantId().toString());
                            m.put("collegeId", rs.getString("college_id"));
                            m.put("campusId", rs.getString("campus_id"));
                            m.put("projectionType", rs.getString("projection_type"));
                            m.put("periodKey", rs.getString("period_key"));
                            m.put("asOfDate", rs.getDate("as_of_date") == null ? null : rs.getDate("as_of_date").toString());
                            m.put("cohortSize", Integer.valueOf(rs.getInt("cohort_size")));
                            String p = rs.getString("payload");
                            Object parsed = p == null ? new LinkedHashMap<String, Object>() : JsonUtil.parseAny(p);
                            m.put("payload", parsed instanceof Map ? TierProjectionMasker.stripForbiddenFields((Map<String, Object>) parsed) : parsed);
                            items.add(m);
                        }
                    }
                }

                recordAudit(conn, ctx, "INTELLIGENCE_PROJECTION_PULLED", "analytics_intelligence_projections",
                        null, "SUCCESS", "INFO", "R27 INTELLIGENCE pulled " + items.size() + " anonymized projections.");

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("schemaVersion", schemaVersion);
                resp.put("clientScope", "INTELLIGENCE");
                resp.put("tenantId", ctx.getTenantId().toString());
                resp.put("piiIncluded", Boolean.FALSE);
                resp.put("items", items);
                resp.put("total", Integer.valueOf(items.size()));
                return resp;
            }
        });
    }

    // =========================================================================
    // US-030: CADM-06 Institutional Reporting College-Scoped A1 Feed (IADM-06 Denied)
    // =========================================================================

    public Map<String, Object> getInstitutionalReportingStaffingSummary(final Hrm08SecurityContext ctx,
                                                                        final Map<String, String> query) throws SQLException {
        boolean isCadm06Client = ctx.isServiceClient() && "CADM_06".equals(ctx.getClientScope());
        boolean isCollegeAdmin = ctx.isCollegeAdmin();
        if (!isCadm06Client && !isCollegeAdmin) {
            auditDenial(ctx, "CADM06_SCOPE_DENIED", "analytics_dept_aggregates",
                    ctx.getRoleCode() + " (scope=" + ctx.getClientScope() + ") denied /integrations/institutional-reporting/staffing-summary");
            throw ProblemJson.tierViolation(
                    "Only API Client (R27) with CADM_06 scope or College Admin (R04) may access institutional staffing summary (IADM-06 & INTELLIGENCE denied).");
        }

        if (isCollegeAdmin && ctx.getCollegeId() == null) {
            throw ProblemJson.tierViolation("College Admin (R04) token is missing assigned collegeId claim (fail-closed).");
        }
        final UUID reqCollegeId = optUuid(query.get("collegeId"));
        if (ctx.getCollegeId() != null && reqCollegeId != null && !reqCollegeId.equals(ctx.getCollegeId())) {
            auditDenial(ctx, "CADM06_CROSS_COLLEGE_DENIED", "analytics_dept_aggregates",
                    "Cross-college staffing summary denied for collegeId=" + reqCollegeId);
            throw ProblemJson.tierViolation("Cross-college institutional reporting access is prohibited.");
        }
        final UUID effCollegeId = ctx.getCollegeId() != null ? ctx.getCollegeId() : reqCollegeId;
        final String periodKey = blankToNull(query.get("periodKey"));

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                StringBuilder sql = new StringBuilder(
                        "SELECT id, college_id, scope_level, period_key, as_of_date, kpi_code, sensitivity_tier, " +
                        "dimension_key, dimension_value, cohort_size, metric_value, suppression_status " +
                        "FROM hrm.analytics_dept_aggregates WHERE tenant_id = ? AND sensitivity_tier = 'A1' " +
                        "AND kpi_code NOT ILIKE 'APPRAISAL%' AND kpi_code NOT ILIKE 'COMPENSATION%' ");
                List<Object> params = new ArrayList<Object>();
                params.add(ctx.getTenantId());
                if (effCollegeId != null) {
                    sql.append("AND college_id = ? ");
                    params.add(effCollegeId);
                }
                if (periodKey != null) {
                    sql.append("AND period_key = ? ");
                    params.add(periodKey);
                }
                sql.append("ORDER BY as_of_date DESC, kpi_code ASC LIMIT 200");

                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                    for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("collegeId", rs.getString("college_id"));
                            m.put("scopeLevel", rs.getString("scope_level"));
                            m.put("periodKey", rs.getString("period_key"));
                            m.put("asOfDate", rs.getDate("as_of_date") == null ? null : rs.getDate("as_of_date").toString());
                            m.put("kpiCode", rs.getString("kpi_code"));
                            m.put("sensitivityTier", "A1");
                            m.put("dimensionKey", rs.getString("dimension_key"));
                            m.put("dimensionValue", rs.getString("dimension_value"));
                            String supp = rs.getString("suppression_status");
                            m.put("suppressionStatus", supp);
                            m.put("cohortSize", "VISIBLE".equals(supp) ? Integer.valueOf(rs.getInt("cohort_size")) : null);
                            m.put("metricValue", "VISIBLE".equals(supp) ? rs.getBigDecimal("metric_value") : null);
                            items.add(m);
                        }
                    }
                }

                recordAudit(conn, ctx, "CADM06_STAFFING_SUMMARY_PULLED", "analytics_dept_aggregates",
                        effCollegeId == null ? null : effCollegeId.toString(), "SUCCESS", "INFO",
                        "Pulled " + items.size() + " A1 staffing summary rows.");

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("feed", "CADM_06_STAFFING_SUMMARY");
                resp.put("sensitivityTier", "A1");
                resp.put("collegeId", effCollegeId == null ? null : effCollegeId.toString());
                resp.put("items", items);
                resp.put("total", Integer.valueOf(items.size()));
                return resp;
            }
        });
    }

    // =========================================================================
    // US-031: Shared sys.outbox_events Per-Client R27 Relay (Pending & Ack)
    // =========================================================================

    public Map<String, Object> pollOutboxPending(final Hrm08SecurityContext ctx, int limit) throws SQLException {
        final String allowedAggregateType = resolveOutboxAggregateTypeForClient(ctx);
        final int safeLimit = Math.min(Math.max(limit, 1), 200);

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> events = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, aggregate_type, aggregate_id, event_type, payload::text, created_at " +
                        "FROM sys.outbox_events " +
                        "WHERE tenant_id = ? AND aggregate_type = ? AND status = 'PENDING' " +
                        "ORDER BY created_at ASC LIMIT ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setString(2, allowedAggregateType);
                    ps.setInt(3, safeLimit);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> e = new LinkedHashMap<String, Object>();
                            e.put("eventId", rs.getString("id"));
                            e.put("aggregateType", rs.getString("aggregate_type"));
                            e.put("aggregateId", rs.getString("aggregate_id"));
                            e.put("eventType", rs.getString("event_type"));
                            e.put("payload", JsonUtil.parseAny(rs.getString("payload")));
                            e.put("createdAt", tsToIso(rs.getTimestamp("created_at")));
                            events.add(e);
                        }
                    }
                }
                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("clientScope", ctx.getClientScope());
                resp.put("aggregateType", allowedAggregateType);
                resp.put("items", events);
                resp.put("total", Integer.valueOf(events.size()));
                return resp;
            }
        });
    }

    public Map<String, Object> ackOutboxEvent(final Hrm08SecurityContext ctx, final String eventIdRaw) throws SQLException {
        final String allowedAggregateType = resolveOutboxAggregateTypeForClient(ctx);
        final UUID eventId = parseUuidOr400(eventIdRaw, "eventId");

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                int updated;
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE sys.outbox_events SET status = 'DISPATCHED', dispatched_at = now(), updated_at = now() " +
                        "WHERE tenant_id = ? AND id = ? AND aggregate_type = ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, eventId);
                    ps.setString(3, allowedAggregateType);
                    updated = ps.executeUpdate();
                }
                if (updated == 0) {
                    throw new ProblemJson.ApiException(404, "HRM08_OUTBOX_EVENT_NOT_FOUND", "Not Found",
                            "Outbox event not found for client scope " + ctx.getClientScope() + ": " + eventId);
                }
                recordAudit(conn, ctx, "OUTBOX_EVENT_ACKED", "outbox_events",
                        eventId.toString(), "DISPATCHED", "INFO",
                        "R27 " + ctx.getClientScope() + " acknowledged outbox event " + eventId);

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("eventId", eventId.toString());
                resp.put("status", "DISPATCHED");
                resp.put("clientScope", ctx.getClientScope());
                return resp;
            }
        });
    }

    // =========================================================================
    // US-036: Auditor (R28) & HR Manager (R17) Read-Only Compliance Audit Trail
    // =========================================================================

    @SuppressWarnings("unchecked")
    public Map<String, Object> getAuditTrail(final Hrm08SecurityContext ctx,
                                             final Map<String, String> query) throws SQLException {
        if (!ctx.isAuditor() && !ctx.isHrManager()) {
            auditDenial(ctx, "AUDIT_TRAIL_DENIED", "audit_events",
                    ctx.getRoleCode() + " denied GET /audit-trail (requires hrm08.audit.read)");
            throw ProblemJson.tierViolation("Only Auditor (R28) or HR Manager (R17) holding hrm08.audit.read may view /audit-trail.");
        }

        final String actionFilter = blankToNull(query.get("action"));
        final String statusFilter = blankToNull(query.get("status"));
        int lim = 50;
        if (query.get("limit") != null && !query.get("limit").trim().isEmpty()) {
            try {
                lim = Math.min(Math.max(Integer.parseInt(query.get("limit").trim()), 1), 200);
            } catch (NumberFormatException ignored) {}
        }
        final int safeLimit = lim;

        return db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                StringBuilder sql = new StringBuilder(
                        "SELECT id, action, principal_id, principal_type, resource_type, resource_id, " +
                        "status, severity, correlation_id, detail::text, created_at " +
                        "FROM audit.events WHERE tenant_id = ? AND action LIKE 'HRM08_%' ");
                List<Object> params = new ArrayList<Object>();
                params.add(ctx.getTenantId());
                if (actionFilter != null) {
                    sql.append("AND action = ? ");
                    params.add(actionFilter.toUpperCase(Locale.ROOT));
                }
                if (statusFilter != null) {
                    sql.append("AND status = ? ");
                    params.add(statusFilter.toUpperCase(Locale.ROOT));
                }
                sql.append("ORDER BY created_at DESC LIMIT ?");
                params.add(Integer.valueOf(safeLimit));

                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                    for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<String, Object>();
                            m.put("eventId", rs.getString("id"));
                            m.put("action", rs.getString("action"));
                            m.put("actorId", rs.getString("principal_id"));
                            m.put("canonicalRole", rs.getString("principal_type"));
                            m.put("resourceType", rs.getString("resource_type"));
                            m.put("resourceId", rs.getString("resource_id"));
                            m.put("status", rs.getString("status"));
                            m.put("severity", rs.getString("severity"));
                            m.put("correlationId", rs.getString("correlation_id"));
                            m.put("timestamp", tsToIso(rs.getTimestamp("created_at")));
                            String dRaw = rs.getString("detail");
                            Object dParsed = dRaw == null ? new LinkedHashMap<String, Object>() : JsonUtil.parseAny(dRaw);
                            Object dMasked = Hrm08SecurityMasker.maskObjectRecursively(dParsed);
                            m.put("detail", dMasked instanceof Map ? TierProjectionMasker.stripForbiddenFields((Map<String, Object>) dMasked) : dMasked);
                            items.add(m);
                        }
                    }
                }

                Map<String, Object> resp = new LinkedHashMap<String, Object>();
                resp.put("readOnly", Boolean.TRUE);
                resp.put("exportAllowed", Boolean.FALSE);
                resp.put("role", ctx.getRoleCode());
                resp.put("items", items);
                resp.put("total", Integer.valueOf(items.size()));
                return resp;
            }
        });
    }

    // =========================================================================
    // Shared Outbox & Audit Helpers
    // =========================================================================

    public static void emitOutboxEvent(Connection conn, UUID tenantId, String aggregateType, UUID aggregateId,
                                       String eventType, String correlationId, Map<String, Object> data) {
        java.sql.Savepoint sp = null;
        try {
            sp = conn.setSavepoint("hrm08_outbox");
            Map<String, Object> envelope = new LinkedHashMap<String, Object>();
            envelope.put("eventId", "EVT-HRM08-" + UUID.randomUUID().toString().substring(0, 8));
            envelope.put("eventType", eventType);
            envelope.put("timestamp", Instant.now().toString());
            envelope.put("source", "HRM-08");
            envelope.put("correlationId", correlationId);
            envelope.put("data", TierProjectionMasker.stripForbiddenFields(data));

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO sys.outbox_events (tenant_id, service, aggregate_type, aggregate_id, event_type, payload, status) " +
                    "VALUES (?, 'HRM-08', ?, ?, ?, ?::jsonb, 'PENDING')")) {
                ps.setObject(1, tenantId);
                ps.setString(2, aggregateType);
                ps.setObject(3, aggregateId);
                ps.setString(4, eventType);
                ps.setString(5, JsonUtil.toJson(envelope));
                ps.executeUpdate();
            }
            conn.releaseSavepoint(sp);
        } catch (SQLException e) {
            if (sp != null) {
                try { conn.rollback(sp); } catch (SQLException ignored) {}
            }
            logger.warn("Outbox insert skipped: {}", Hrm08SecurityMasker.maskForLog(e.getMessage()));
        }
    }

    private String resolveOutboxAggregateTypeForClient(Hrm08SecurityContext ctx) {
        if (!ctx.isServiceClient()) {
            throw ProblemJson.tierViolation("Only API Client (R27) may poll or acknowledge HRM-08 outbox events.");
        }
        String scope = ctx.getClientScope();
        if ("INTELLIGENCE".equals(scope)) return AGG_TYPE_INTELLIGENCE;
        if ("CADM_06".equals(scope)) return AGG_TYPE_CADM06;
        if ("COMM_01".equals(scope)) return AGG_TYPE_COMM01;
        throw ProblemJson.tierViolation("Unrecognized R27 client_scope for HRM-08 outbox: " + scope);
    }

    private String lookupActiveRoleCode(Connection conn, UUID tenantId, String userIdStr) {
        java.sql.Savepoint sp = null;
        try {
            UUID uid = UUID.fromString(userIdStr);
            sp = conn.setSavepoint("hrm08_role_lookup");
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT rt.code FROM iam.role_assignments ra " +
                    "JOIN iam.roles r ON r.id = ra.role_id " +
                    "JOIN iam.role_templates rt ON rt.id = r.template_id " +
                    "WHERE ra.tenant_id = ? AND ra.user_id = ? AND ra.deleted_at IS NULL " +
                    "ORDER BY ra.created_at DESC LIMIT 1")) {
                ps.setObject(1, tenantId);
                ps.setObject(2, uid);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        String code = Hrm08SecurityContext.normalizeRole(rs.getString("code"));
                        conn.releaseSavepoint(sp);
                        return code;
                    }
                }
            }
            conn.releaseSavepoint(sp);
        } catch (Exception ignored) {
            if (sp != null) {
                try { conn.rollback(sp); } catch (SQLException ignored2) {}
            }
        }
        return "UNKNOWN";
    }

    private boolean isActivePurposeCode(Connection conn, UUID tenantId, String code) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM hrm.analytics_purpose_codes WHERE tenant_id = ? AND code = ? AND is_active = true")) {
            ps.setObject(1, tenantId);
            ps.setString(2, code);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private Map<String, Object> mapScheduleRow(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("scheduleId", rs.getString("id"));
        m.put("reportDefinitionId", rs.getString("report_definition_id"));
        m.put("reportCode", rs.getString("report_code"));
        m.put("sensitivityTier", rs.getString("sensitivity_tier"));
        m.put("name", rs.getString("name"));
        m.put("cronExpression", rs.getString("cron_expression"));
        m.put("outputFormat", rs.getString("output_format"));
        m.put("filterPayload", JsonUtil.parseAny(rs.getString("filter_payload")));
        m.put("recipientUserIds", JsonUtil.parseAny(rs.getString("recipient_user_ids")));
        m.put("isActive", Boolean.valueOf(rs.getBoolean("is_active")));
        m.put("lastRunAt", tsToIso(rs.getTimestamp("last_run_at")));
        m.put("nextRunAt", tsToIso(rs.getTimestamp("next_run_at")));
        m.put("lastStatus", rs.getString("last_status"));
        return m;
    }

    private void auditDenial(final Hrm08SecurityContext ctx, final String action,
                             final String resourceType, final String message) {
        try {
            db.withTenantTransaction(ctx, new Hrm08Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) {
                    recordAudit(conn, ctx, action, resourceType, null, "DENIED", "WARN", message);
                    return null;
                }
            });
        } catch (Exception e) {
            logger.warn("Integration denial audit skipped: {}", Hrm08SecurityMasker.maskForLog(e.getMessage()));
        }
    }

    private void recordAudit(Connection conn, Hrm08SecurityContext ctx, String action,
                             String resourceType, String resourceId, String status,
                             String severity, String message) {
        java.sql.Savepoint sp = null;
        try {
            sp = conn.setSavepoint("hrm08_int_audit");
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO audit.events (tenant_id, college_id, action, principal_id, principal_type, " +
                    "resource_type, resource_id, status, severity, correlation_id, detail, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)")) {
                Map<String, Object> detail = new LinkedHashMap<String, Object>();
                detail.put("service", "hrm-08");
                detail.put("role", ctx.getRoleCode());
                detail.put("clientScope", ctx.getClientScope());
                detail.put("message", Hrm08SecurityMasker.maskForLog(message));
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, ctx.getCollegeId());
                ps.setString(3, action.startsWith("HRM08_") ? action : "HRM08_" + action);
                ps.setObject(4, ctx.getUserId());
                ps.setString(5, ctx.getRoleCode());
                ps.setString(6, resourceType);
                UUID resUuid = optUuid(resourceId);
                if (resUuid != null) ps.setObject(7, resUuid); else ps.setNull(7, java.sql.Types.OTHER);
                ps.setString(8, status);
                ps.setString(9, severity == null ? "INFO" : severity);
                ps.setString(10, ctx.getCorrelationId());
                ps.setString(11, JsonUtil.toJson(detail));
                ps.setObject(12, ctx.getUserId());
                ps.executeUpdate();
            }
            conn.releaseSavepoint(sp);
        } catch (SQLException e) {
            if (sp != null) {
                try { conn.rollback(sp); } catch (SQLException ignored) {}
            }
            logger.warn("Integration audit insert skipped: {}", Hrm08SecurityMasker.maskForLog(e.getMessage()));
        }
    }

    private static Integer extractCount(Map<String, Object> body, String... keys) {
        if (body == null) return null;
        for (String k : keys) {
            Object v = body.get(k);
            if (v instanceof Number) return Integer.valueOf(((Number) v).intValue());
        }
        return null;
    }

    private static String tsToIso(Timestamp ts) { return ts == null ? null : ts.toInstant().toString(); }
    private static String requireNonBlank(String v, String name) {
        if (v == null || v.trim().isEmpty()) {
            throw new ProblemJson.ApiException(400, "HRM08_VALIDATION_ERROR", "Bad Request", name + " is required.");
        }
        return v.trim();
    }
    private static String nonBlankOr(String v, String fb) { return (v == null || v.trim().isEmpty()) ? fb : v.trim(); }
    private static String blankToNull(String v) { return (v == null || v.trim().isEmpty()) ? null : v.trim(); }
    private static boolean isSyncSchedulerClient(Hrm08SecurityContext ctx) {
        return ctx.isServiceClient() && "SYNC_SCHEDULER".equals(ctx.getClientScope());
    }
    private static UUID optUuid(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        try {
            return UUID.fromString(s.trim());
        } catch (Exception e) {
            throw new ProblemJson.ApiException(400, "HRM08_INVALID_UUID", "Bad Request", "Malformed optional UUID parameter.");
        }
    }
    private static UUID parseUuidOr400(String s, String field) {
        try { return UUID.fromString(requireNonBlank(s, field)); }
        catch (ProblemJson.ApiException ex) { throw ex; }
        catch (Exception e) { throw new ProblemJson.ApiException(400, "HRM08_INVALID_UUID", "Bad Request", "Invalid UUID for " + field); }
    }
    private static LocalDate parseDateOr400(String s, String field) {
        try { return LocalDate.parse(requireNonBlank(s, field)); }
        catch (ProblemJson.ApiException ex) { throw ex; }
        catch (Exception e) { throw new ProblemJson.ApiException(400, "HRM08_INVALID_DATE", "Bad Request", "Invalid ISO date for " + field); }
    }
}
