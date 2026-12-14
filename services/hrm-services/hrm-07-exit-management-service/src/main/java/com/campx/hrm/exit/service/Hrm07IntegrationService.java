package com.campx.hrm.exit.service;

import com.campx.hrm.exit.domain.ExitStateMachine;
import com.campx.hrm.exit.integration.Hrm07DownstreamClient;
import com.campx.hrm.exit.persistence.Hrm07Database;
import com.campx.hrm.exit.security.Hrm07SecurityContext;
import com.campx.hrm.exit.util.JsonUtil;
import com.campx.hrm.exit.util.ProblemJson;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gate G5 Integrations Service:
 * - US-009: Upcoming-separation worklist from HRM-01 (excluding active ExitCase)
 * - US-026 & US-047: R27/CADM-02 IAM revocation & restore ack endpoints
 * - US-028: CLOSURE_PARTIAL_FAILED -> CLOSED_SEPARATED idempotent retry & dual-signed post-closure addenda
 * - US-029: 30-day / max-5-download post-exit letter token redemption & HR re-issue
 * - US-030: sys.outbox_events R27 polling & ack relay
 * - US-033: HRM-08 k-anonymized (k >= 3) attrition analytics feed
 */
public class Hrm07IntegrationService {

    private static final SecureRandom RNG = new SecureRandom();
    private static final int MAX_LETTER_DOWNLOADS = 5;

    private final Hrm07DomainService core;

    public Hrm07IntegrationService(Hrm07DomainService core) {
        this.core = core;
    }

    // =========================================================================
    // US-009 — Upcoming-Separation Worklist (HRM-01 -> exclude active ExitCase)
    // =========================================================================

    @SuppressWarnings("unchecked")
    public Map<String, Object> getUpcomingSeparationsWorklist(final Hrm07SecurityContext ctx, int days) {
        if (!ctx.isHr() && !ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only HR (R17/R18) or Principal (R05) may access the upcoming-separations worklist.");
        }
        final int safeDays = Math.min(Math.max(days, 1), 365);
        Hrm07DownstreamClient.CallResult h1 = core.getDownstreamClient().getHrm01UpcomingSeparations(ctx, safeDays);

        final Set<String> activeEmpIds = core.executeTenant(ctx, new Hrm07Database.SqlWork<Set<String>>() {
            @Override
            public Set<String> apply(Connection conn) throws SQLException {
                Set<String> ids = new HashSet<String>();
                String sql = "SELECT employee_id FROM hrm.exit_cases WHERE tenant_id = ? " +
                        "AND status NOT IN ('CLOSED_SEPARATED','WITHDRAWN','REJECTED','CANCELLED','REVERSED')";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) ids.add(rs.getObject("employee_id").toString());
                    }
                }
                return ids;
            }
        });

        List<Map<String, Object>> filtered = new ArrayList<Map<String, Object>>();
        int excludedActive = 0;
        if (h1.isSuccess() && h1.body != null && h1.body.get("items") instanceof List) {
            List<?> rawItems = (List<?>) h1.body.get("items");
            for (Object o : rawItems) {
                if (!(o instanceof Map)) continue;
                Map<String, Object> item = (Map<String, Object>) o;
                String empId = String.valueOf(item.get("employeeId"));
                if (activeEmpIds.contains(empId)) {
                    excludedActive++;
                } else {
                    filtered.add(item);
                }
            }
        }

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("days", Integer.valueOf(safeDays));
        out.put("source", h1.isSuccess() ? "HRM-01" : "HRM-01_UNAVAILABLE");
        out.put("excludedActiveExitCases", Integer.valueOf(excludedActive));
        out.put("items", filtered);
        out.put("total", Integer.valueOf(filtered.size()));
        return out;
    }

    // =========================================================================
    // US-026 & US-047 — R27/CADM-02 IAM Revocation & Restore Acknowledgements
    // =========================================================================

    public Map<String, Object> ackIamRevocation(final Hrm07SecurityContext ctx, final UUID caseId,
                                                final Map<String, Object> body, final String idempotencyKey) {
        if (!ctx.isServiceClient()) {
            throw new ProblemJson.ApiException(403, "HRM07_SERVICE_CLIENT_ONLY", "Forbidden",
                    "Only Service Client (R27) holding hrm07.outbox.consume may acknowledge IAM revocations.");
        }
        final String ackStatus = JsonUtil.strOr(body, "ackStatus", "ACKNOWLEDGED").toUpperCase(Locale.ROOT);
        final String iamJobRef = JsonUtil.strOr(body, "iamJobRef", "cadm02-rev-" + caseId.toString().substring(0, 8));

        try {
            return core.getDb().withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Map<String, Object>>() {
                @Override
                public Map<String, Object> apply(Connection conn) throws SQLException {
                    Timestamp existingAck = null;
                    try (PreparedStatement chk = conn.prepareStatement(
                            "SELECT revocation_acked_at FROM hrm.exit_cases WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                        chk.setObject(1, ctx.getTenantId());
                        chk.setObject(2, caseId);
                        try (ResultSet rs = chk.executeQuery()) {
                            if (!rs.next()) {
                                throw new ProblemJson.ApiException(404, "HRM07_NOT_FOUND", "Not Found", "Exit case not found.");
                            }
                            existingAck = rs.getTimestamp("revocation_acked_at");
                        }
                    }
                    boolean replay = (existingAck != null);
                    if (!replay && "ACKNOWLEDGED".equals(ackStatus)) {
                        try (PreparedStatement upd = conn.prepareStatement(
                                "UPDATE hrm.exit_cases SET revocation_acked_at = now(), revocation_acked_by = ?, " +
                                "updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                            upd.setObject(1, ctx.getUserId());
                            upd.setObject(2, ctx.getTenantId());
                            upd.setObject(3, caseId);
                            upd.executeUpdate();
                        }
                    }
                    core.writeAudit(conn, ctx, "HRM07_IAM_REVOCATION_ACKED", "EXIT_CASE", caseId, "SUCCESS",
                            "{\"ackStatus\":\"" + ackStatus + "\",\"iamJobRef\":\"" + iamJobRef + "\",\"replay\":" + replay + "}");
                    Map<String, Object> out = new LinkedHashMap<String, Object>();
                    out.put("caseId", caseId.toString());
                    out.put("ackStatus", ackStatus);
                    out.put("iamJobRef", iamJobRef);
                    out.put("idempotentReplay", Boolean.valueOf(replay));
                    return out;
                }
            });
        } catch (ProblemJson.ApiException ex) {
            throw ex;
        } catch (SQLException ex) {
            throw new ProblemJson.ApiException(500, "HRM07_DB_ERROR", "Internal Server Error", "Failed to record IAM revocation ack.");
        }
    }

    public Map<String, Object> ackIamRestore(final Hrm07SecurityContext ctx, final UUID caseId,
                                             final Map<String, Object> body, final String idempotencyKey) {
        if (!ctx.isServiceClient()) {
            throw new ProblemJson.ApiException(403, "HRM07_SERVICE_CLIENT_ONLY", "Forbidden",
                    "Only Service Client (R27) holding hrm07.outbox.consume may acknowledge IAM access restores.");
        }
        final String ackStatus = JsonUtil.strOr(body, "ackStatus", "ACKNOWLEDGED").toUpperCase(Locale.ROOT);
        final String iamJobRef = JsonUtil.strOr(body, "iamJobRef", "cadm02-rst-" + caseId.toString().substring(0, 8));

        try {
            return core.getDb().withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Map<String, Object>>() {
                @Override
                public Map<String, Object> apply(Connection conn) throws SQLException {
                    Timestamp existingAck = null;
                    String status;
                    try (PreparedStatement chk = conn.prepareStatement(
                            "SELECT status, restore_acked_at FROM hrm.exit_cases WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                        chk.setObject(1, ctx.getTenantId());
                        chk.setObject(2, caseId);
                        try (ResultSet rs = chk.executeQuery()) {
                            if (!rs.next()) {
                                throw new ProblemJson.ApiException(404, "HRM07_NOT_FOUND", "Not Found", "Exit case not found.");
                            }
                            status = rs.getString("status");
                            existingAck = rs.getTimestamp("restore_acked_at");
                        }
                    }
                    if (!"REVERSED".equals(status) && !"WITHDRAWN".equals(status)) {
                        throw new ProblemJson.ApiException(422, "HRM07_INVALID_STATE", "Unprocessable Entity",
                                "Access restore ack is only valid for REVERSED or WITHDRAWN cases.");
                    }
                    boolean replay = (existingAck != null);
                    if (!replay && "ACKNOWLEDGED".equals(ackStatus)) {
                        try (PreparedStatement upd = conn.prepareStatement(
                                "UPDATE hrm.exit_cases SET restore_acked_at = now(), restore_acked_by = ?, " +
                                "updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                            upd.setObject(1, ctx.getUserId());
                            upd.setObject(2, ctx.getTenantId());
                            upd.setObject(3, caseId);
                            upd.executeUpdate();
                        }
                    }
                    core.writeAudit(conn, ctx, "HRM07_IAM_RESTORE_ACKED", "EXIT_CASE", caseId, "SUCCESS",
                            "{\"ackStatus\":\"" + ackStatus + "\",\"iamJobRef\":\"" + iamJobRef + "\",\"replay\":" + replay + "}");
                    Map<String, Object> out = new LinkedHashMap<String, Object>();
                    out.put("caseId", caseId.toString());
                    out.put("caseStatus", status);
                    out.put("ackStatus", ackStatus);
                    out.put("iamJobRef", iamJobRef);
                    out.put("idempotentReplay", Boolean.valueOf(replay));
                    return out;
                }
            });
        } catch (ProblemJson.ApiException ex) {
            throw ex;
        } catch (SQLException ex) {
            throw new ProblemJson.ApiException(500, "HRM07_DB_ERROR", "Internal Server Error", "Failed to record IAM restore ack.");
        }
    }

    // =========================================================================
    // US-028 — CLOSURE_PARTIAL_FAILED Retry & Dual-Signed Post-Closure Addenda
    // =========================================================================

    public Map<String, Object> retryClosure(final Hrm07SecurityContext ctx, final UUID caseId, final String idempotencyKey) {
        final Map<String, Object> snapInfo = core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID delId = ctx.isDelegateEligibleRole()
                        ? Hrm07ApprovalWorkflowService.findActiveDelegationId(conn, ctx.getTenantId(), ctx.getUserId(), caseId)
                        : null;
                if (!ctx.isHrManager() && !ctx.isPrincipal() && delId == null) {
                    throw new ProblemJson.ApiException(403, "HRM07_DELEGATION_REQUIRED", "Forbidden",
                            "Only eligible closers {R17, R05, valid R05 delegate} may retry closure handoff.");
                }
                String sql = "SELECT c.status, c.employee_id, c.separation_type, c.approved_lwd, " +
                        "s.id AS snap_id, s.hrm01_final_status, s.hrm01_exit_reason " +
                        "FROM hrm.exit_cases c " +
                        "LEFT JOIN hrm.exit_closure_snapshots s ON s.tenant_id = c.tenant_id AND s.exit_case_id = c.id " +
                        "WHERE c.tenant_id = ? AND c.id = ? ORDER BY s.attempt_no DESC LIMIT 1";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, caseId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ProblemJson.ApiException(404, "HRM07_NOT_FOUND", "Not Found", "Exit case not found.");
                        }
                        Map<String, Object> m = new LinkedHashMap<String, Object>();
                        m.put("status", rs.getString("status"));
                        m.put("employeeId", rs.getObject("employee_id").toString());
                        m.put("separationType", rs.getString("separation_type"));
                        m.put("approvedLwd", rs.getDate("approved_lwd") != null ? rs.getDate("approved_lwd").toString() : null);
                        m.put("snapshotId", rs.getObject("snap_id") != null ? rs.getObject("snap_id").toString() : null);
                        m.put("hrm01FinalStatus", rs.getString("hrm01_final_status"));
                        m.put("hrm01ExitReason", rs.getString("hrm01_exit_reason"));
                        return m;
                    }
                }
            }
        });

        String currentStatus = String.valueOf(snapInfo.get("status"));
        if (ExitStateMachine.CLOSED_SEPARATED.equals(currentStatus)) {
            Map<String, Object> replay = new LinkedHashMap<String, Object>();
            replay.put("caseId", caseId.toString());
            replay.put("status", ExitStateMachine.CLOSED_SEPARATED);
            replay.put("snapshotId", snapInfo.get("snapshotId"));
            replay.put("idempotentReplay", Boolean.TRUE);
            return replay;
        }
        if (!ExitStateMachine.CLOSURE_PARTIAL_FAILED.equals(currentStatus)) {
            throw new ProblemJson.ApiException(422, "HRM07_INVALID_STATE", "Unprocessable Entity",
                    "retry-closure is only valid from CLOSURE_PARTIAL_FAILED (current: " + currentStatus + ").");
        }

        UUID empId = UUID.fromString(String.valueOf(snapInfo.get("employeeId")));
        String h1Status = snapInfo.get("hrm01FinalStatus") != null ? String.valueOf(snapInfo.get("hrm01FinalStatus")) : "EXITED";
        String exitReason = snapInfo.get("hrm01ExitReason") != null ? String.valueOf(snapInfo.get("hrm01ExitReason")) : null;
        String approvedLwd = snapInfo.get("approvedLwd") != null ? String.valueOf(snapInfo.get("approvedLwd")) : null;

        core.getDownstreamClient().notifyHrm01StatusHandoff(ctx, empId, caseId, h1Status, exitReason, approvedLwd,
                "hrm07-retry-h1-" + caseId);
        Map<String, Object> fnf = new LinkedHashMap<String, Object>();
        fnf.put("caseId", caseId.toString());
        fnf.put("employeeId", empId.toString());
        fnf.put("separationType", snapInfo.get("separationType"));
        fnf.put("approvedLwd", approvedLwd);
        fnf.put("snapshotId", snapInfo.get("snapshotId"));
        core.getDownstreamClient().notifyHrm05FinalFnf(ctx, fnf, "hrm07-retry-h5-" + caseId);

        // Transition CLOSURE_PARTIAL_FAILED -> CLOSED_SEPARATED without ever updating append-only exit_closure_snapshots
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET status = 'CLOSED_SEPARATED', handoff_status = 'COMPLETED', " +
                        "hrm01_handoff_status = 'SUCCEEDED', hrm05_handoff_status = 'SUCCEEDED', " +
                        "updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status = 'CLOSURE_PARTIAL_FAILED'")) {
                    upd.setObject(1, ctx.getUserId());
                    upd.setObject(2, ctx.getTenantId());
                    upd.setObject(3, caseId);
                    upd.executeUpdate();
                }
                core.writeStageHistory(conn, ctx, caseId, ExitStateMachine.CLOSURE_PARTIAL_FAILED,
                        ExitStateMachine.CLOSED_SEPARATED, "CLOSURE_RETRY_SUCCEEDED",
                        "Idempotent closure handoff retry succeeded" + (idempotencyKey != null ? " [idem:" + idempotencyKey + "]" : ""));
                core.writeAudit(conn, ctx, "HRM07_CLOSURE_RETRY_SUCCEEDED", "EXIT_CASE", caseId, "SUCCESS",
                        "{\"snapshotId\":\"" + snapInfo.get("snapshotId") + "\"}");
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("caseId", caseId.toString());
                out.put("status", ExitStateMachine.CLOSED_SEPARATED);
                out.put("snapshotId", snapInfo.get("snapshotId"));
                out.put("idempotentReplay", Boolean.FALSE);
                return out;
            }
        });
    }

    public Map<String, Object> listPostClosureAddenda(final Hrm07SecurityContext ctx, final UUID caseId) {
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                String sql = "SELECT id, closure_snapshot_id, addendum_no, unit_code, recovery_amount, reason, " +
                        "approver_1_id, approver_1_role, approver_2_id, approver_2_role, hrm05_addendum_ref, created_at " +
                        "FROM hrm.exit_post_closure_addenda WHERE tenant_id = ? AND exit_case_id = ? ORDER BY addendum_no ASC";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, caseId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("closureSnapshotId", rs.getObject("closure_snapshot_id").toString());
                            row.put("addendumNo", Integer.valueOf(rs.getInt("addendum_no")));
                            row.put("unitCode", rs.getString("unit_code"));
                            row.put("recoveryAmount", rs.getBigDecimal("recovery_amount").toPlainString());
                            row.put("reason", rs.getString("reason"));
                            row.put("approver1Id", rs.getObject("approver_1_id").toString());
                            row.put("approver1Role", rs.getString("approver_1_role"));
                            row.put("approver2Id", rs.getObject("approver_2_id").toString());
                            row.put("approver2Role", rs.getString("approver_2_role"));
                            row.put("hrm05AddendumRef", rs.getString("hrm05_addendum_ref"));
                            row.put("createdAt", rs.getTimestamp("created_at").toInstant().toString());
                            items.add(row);
                        }
                    }
                }
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("caseId", caseId.toString());
                out.put("items", items);
                out.put("total", Integer.valueOf(items.size()));
                return out;
            }
        });
    }

    public Map<String, Object> createPostClosureAddendum(final Hrm07SecurityContext ctx, final UUID caseId,
                                                         final Map<String, Object> body, final String idempotencyKey) {
        if (!ctx.isHrManager() && !ctx.isFinanceManager() && !ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Post-closure addenda require dual R17 + R15 (or R05 substitute) authorization.");
        }
        final String unitCode = JsonUtil.strOr(body, "unitCode", "FINANCE").toUpperCase(Locale.ROOT);
        final String reason = JsonUtil.str(body, "reason");
        if (reason == null || reason.trim().isEmpty()) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", "reason is required.");
        }
        final Object amtRaw = body.get("recoveryAmount") != null ? body.get("recoveryAmount") : body.get("amount");
        final BigDecimal recoveryAmount;
        try {
            recoveryAmount = new BigDecimal(String.valueOf(amtRaw));
        } catch (Exception ex) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", "Valid positive recoveryAmount is required.");
        }
        if (recoveryAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", "recoveryAmount must be > 0.");
        }
        final String coSignerRaw = JsonUtil.str(body, "coSignerUserId");
        final String coSignRole = Hrm07SecurityContext.normalizeRole(JsonUtil.strOr(body, "coSignRole",
                ctx.isHrManager() ? "FINANCE_MANAGER" : "HR_MANAGER"));
        if (coSignerRaw == null || coSignerRaw.trim().isEmpty()) {
            throw new ProblemJson.ApiException(400, "HRM07_DUAL_SIGN_REQUIRED", "Bad Request",
                    "Dual sign-off requires coSignerUserId and coSignRole (R17 + R15, or R05 substitute).");
        }
        final UUID coSignerId = UUID.fromString(coSignerRaw.trim());
        if (coSignerId.equals(ctx.getUserId())) {
            throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                    "SoD violation: post-closure addendum requires two distinct signers (R17 + R15 or R05 substitute).");
        }
        if (!"HR_MANAGER".equals(coSignRole) && !"FINANCE_MANAGER".equals(coSignRole) && !"PRINCIPAL".equals(coSignRole)) {
            throw new ProblemJson.ApiException(422, "HRM07_INVALID_COSIGN_ROLE", "Unprocessable Entity",
                    "coSignRole must be HR_MANAGER (R17), FINANCE_MANAGER (R15), or PRINCIPAL (R05 substitute).");
        }

        Map<String, Object> created = core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Hrm07ApprovalWorkflowService.CaseHeader c = Hrm07ApprovalWorkflowService.loadCaseHeader(conn, ctx.getTenantId(), caseId);
                if (!ExitStateMachine.CLOSED_SEPARATED.equals(c.status)) {
                    throw new ProblemJson.ApiException(422, "HRM07_INVALID_STATE", "Unprocessable Entity",
                            "Post-closure addenda can only be appended after CLOSED_SEPARATED.");
                }
                if (Hrm07ApprovalWorkflowService.isSelf(ctx, c)
                        || (c.employeeUserId != null && c.employeeUserId.equals(coSignerId))) {
                    core.writeAudit(conn, ctx, "HRM07_SOD_REFUSED", "EXIT_POST_CLOSURE_ADDENDUM", caseId, "DENIED",
                            "{\"rule\":\"ADDENDUM_SELF_APPROVAL\"}");
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                            "Separating employee cannot be either signer of a post-closure addendum.");
                }
                UUID snapId;
                try (PreparedStatement sp = conn.prepareStatement(
                        "SELECT id FROM hrm.exit_closure_snapshots WHERE tenant_id = ? AND exit_case_id = ? ORDER BY attempt_no DESC LIMIT 1")) {
                    sp.setObject(1, ctx.getTenantId());
                    sp.setObject(2, caseId);
                    try (ResultSet rs = sp.executeQuery()) {
                        if (!rs.next()) {
                            throw new ProblemJson.ApiException(404, "HRM07_SNAPSHOT_NOT_FOUND", "Not Found", "Closure snapshot not found.");
                        }
                        snapId = (UUID) rs.getObject("id");
                    }
                }
                int nextNo = 1;
                try (PreparedStatement np = conn.prepareStatement(
                        "SELECT COALESCE(MAX(addendum_no), 0) + 1 FROM hrm.exit_post_closure_addenda WHERE tenant_id = ? AND exit_case_id = ?")) {
                    np.setObject(1, ctx.getTenantId());
                    np.setObject(2, caseId);
                    try (ResultSet rs = np.executeQuery()) {
                        if (rs.next()) nextNo = rs.getInt(1);
                    }
                }
                UUID addId = UUID.randomUUID();
                String hrm05Ref = "HRM05-ADD-" + addId.toString().substring(0, 8);
                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO hrm.exit_post_closure_addenda " +
                        "(id, tenant_id, exit_case_id, closure_snapshot_id, addendum_no, unit_code, recovery_amount, reason, " +
                        "approver_1_id, approver_1_role, approver_2_id, approver_2_role, hrm05_addendum_ref, hrm05_dispatched_at, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now(), ?)")) {
                    ins.setObject(1, addId);
                    ins.setObject(2, ctx.getTenantId());
                    ins.setObject(3, caseId);
                    ins.setObject(4, snapId);
                    ins.setInt(5, nextNo);
                    ins.setString(6, unitCode);
                    ins.setBigDecimal(7, recoveryAmount);
                    ins.setString(8, reason);
                    ins.setObject(9, ctx.getUserId());
                    ins.setString(10, ctx.getRoleCode());
                    ins.setObject(11, coSignerId);
                    ins.setString(12, coSignRole);
                    ins.setString(13, hrm05Ref);
                    ins.setObject(14, ctx.getUserId());
                    ins.executeUpdate();
                }

                Map<String, Object> evt = new LinkedHashMap<String, Object>();
                evt.put("eventType", "EmployeePostClosureAddendumRecorded");
                evt.put("source", "HRM-07");
                evt.put("tenantId", ctx.getTenantId().toString());
                evt.put("exitCaseId", caseId.toString());
                evt.put("addendumId", addId.toString());
                evt.put("employeeRef", c.employeeId.toString());
                evt.put("unitCode", unitCode);
                evt.put("recoveryAmount", recoveryAmount.toPlainString());
                core.insertOutbox(conn, ctx.getTenantId(), "EXIT_CASE", caseId, "EmployeePostClosureAddendumRecorded", evt);
                core.writeAudit(conn, ctx, "HRM07_POST_CLOSURE_ADDENDUM_CREATED", "EXIT_POST_CLOSURE_ADDENDUM", addId, "SUCCESS",
                        "{\"unitCode\":\"" + unitCode + "\",\"addendumNo\":" + nextNo + "}");

                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", addId.toString());
                out.put("caseId", caseId.toString());
                out.put("employeeId", c.employeeId.toString());
                out.put("closureSnapshotId", snapId.toString());
                out.put("addendumNo", Integer.valueOf(nextNo));
                out.put("unitCode", unitCode);
                out.put("recoveryAmount", recoveryAmount.toPlainString());
                out.put("hrm05AddendumRef", hrm05Ref);
                return out;
            }
        });

        // Notify HRM-05 supplementary late-dues intake (non-blocking if offline)
        core.getDownstreamClient().notifyHrm05PostClosureAddendum(ctx, created,
                idempotencyKey != null ? idempotencyKey : "hrm07-add-" + created.get("id"));
        return created;
    }

    // =========================================================================
    // US-029 — 30-Day / Max-5-Download Letter Token Redemption & HR Re-Issue
    // =========================================================================

    public Map<String, Object> reissueLetterToken(final Hrm07SecurityContext ctx, final UUID caseId) {
        if (!ctx.isHr()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) or HR Officer (R18) may re-issue post-exit letter download tokens.");
        }
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Hrm07ApprovalWorkflowService.CaseHeader c = Hrm07ApprovalWorkflowService.loadCaseHeader(conn, ctx.getTenantId(), caseId);
                if (!ExitStateMachine.CLOSED_SEPARATED.equals(c.status)) {
                    throw new ProblemJson.ApiException(422, "HRM07_INVALID_STATE", "Unprocessable Entity",
                            "Letter download tokens can only be re-issued for CLOSED_SEPARATED cases.");
                }
                String rawToken = generateHighEntropyToken();
                String tokenHash = sha256Hex(rawToken);
                Instant expiresAt = Instant.now().plusSeconds(86400L * 30);
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET letter_token_hash = ?, letter_token_expires_at = ?, letter_download_count = 0, " +
                        "updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                    upd.setString(1, tokenHash);
                    upd.setTimestamp(2, Timestamp.from(expiresAt));
                    upd.setObject(3, ctx.getUserId());
                    upd.setObject(4, ctx.getTenantId());
                    upd.setObject(5, caseId);
                    upd.executeUpdate();
                }
                core.writeAudit(conn, ctx, "HRM07_LETTER_REISSUED", "EXIT_CASE", caseId, "SUCCESS",
                        "{\"maxDownloads\":" + MAX_LETTER_DOWNLOADS + "}");
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("caseId", caseId.toString());
                out.put("downloadToken", rawToken);
                out.put("expiresAt", expiresAt.toString());
                out.put("maxDownloads", Integer.valueOf(MAX_LETTER_DOWNLOADS));
                out.put("remainingDownloads", Integer.valueOf(MAX_LETTER_DOWNLOADS));
                return out;
            }
        });
    }

    public Map<String, Object> redeemLetterDownload(final Hrm07SecurityContext ctx, final UUID caseId, final Map<String, Object> body) {
        final String suppliedToken = JsonUtil.str(body, "downloadToken");
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                String sql = "SELECT c.status, c.employee_user_id, c.letter_token_hash, c.letter_token_expires_at, c.letter_download_count, " +
                        "s.letter_type, s.letter_document_ref, s.verification_code " +
                        "FROM hrm.exit_cases c " +
                        "LEFT JOIN hrm.exit_closure_snapshots s ON s.tenant_id = c.tenant_id AND s.exit_case_id = c.id " +
                        "WHERE c.tenant_id = ? AND c.id = ? ORDER BY s.attempt_no DESC LIMIT 1";
                String status;
                UUID empUserId;
                String storedHash;
                Timestamp expiresAt;
                int count;
                String letterType;
                UUID docRef;
                String verifCode;
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, caseId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ProblemJson.ApiException(404, "HRM07_NOT_FOUND", "Not Found", "Exit case not found.");
                        }
                        status = rs.getString("status");
                        empUserId = (UUID) rs.getObject("employee_user_id");
                        storedHash = rs.getString("letter_token_hash");
                        expiresAt = rs.getTimestamp("letter_token_expires_at");
                        count = rs.getInt("letter_download_count");
                        letterType = rs.getString("letter_type");
                        docRef = (UUID) rs.getObject("letter_document_ref");
                        verifCode = rs.getString("verification_code");
                    }
                }
                boolean isOwner = empUserId != null && empUserId.equals(ctx.getUserId());
                if (!isOwner && !ctx.isHr()) {
                    throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                            "Only the separated employee or HR (R17/R18) may download exit letters.");
                }
                if (!ExitStateMachine.CLOSED_SEPARATED.equals(status)) {
                    throw new ProblemJson.ApiException(422, "HRM07_INVALID_STATE", "Unprocessable Entity",
                            "Exit letters are only available after CLOSED_SEPARATED.");
                }
                if (suppliedToken != null && !suppliedToken.trim().isEmpty() && storedHash != null) {
                    if (!sha256Hex(suppliedToken.trim()).equals(storedHash)) {
                        throw new ProblemJson.ApiException(403, "HRM07_INVALID_LETTER_TOKEN", "Forbidden", "Invalid letter download token.");
                    }
                }
                if (expiresAt == null || expiresAt.toInstant().isBefore(Instant.now())) {
                    throw new ProblemJson.ApiException(410, "HRM07_LETTER_TOKEN_EXPIRED", "Gone",
                            "30-day post-exit letter download window has expired; request HR re-issue.");
                }
                if (count >= MAX_LETTER_DOWNLOADS) {
                    throw new ProblemJson.ApiException(410, "HRM07_LETTER_DOWNLOAD_LIMIT_REACHED", "Gone",
                            "Maximum 5 downloads reached for this token; request HR re-issue.");
                }
                int nextCount = count + 1;
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET letter_download_count = ?, updated_at = now(), row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND letter_download_count = ?")) {
                    upd.setInt(1, nextCount);
                    upd.setObject(2, ctx.getTenantId());
                    upd.setObject(3, caseId);
                    upd.setInt(4, count);
                    if (upd.executeUpdate() == 0) {
                        throw new ProblemJson.ApiException(409, "HRM07_CONCURRENT_DOWNLOAD", "Conflict", "Concurrent download; retry.");
                    }
                }
                core.writeAudit(conn, ctx, "HRM07_LETTER_DOWNLOADED", "EXIT_CASE", caseId, "SUCCESS",
                        "{\"downloadCount\":" + nextCount + ",\"letterType\":\"" + letterType + "\"}");

                String stm06DownloadPath = null;
                if (docRef != null) {
                    Hrm07DownstreamClient.CallResult stm = core.getDownstreamClient().requestStm06DownloadToken(ctx, docRef);
                    if (stm.isSuccess() && stm.body != null && stm.body.get("downloadPath") != null) {
                        stm06DownloadPath = String.valueOf(stm.body.get("downloadPath"));
                    }
                }

                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("caseId", caseId.toString());
                out.put("letterType", letterType);
                out.put("verificationCode", verifCode);
                out.put("downloadCount", Integer.valueOf(nextCount));
                out.put("remainingDownloads", Integer.valueOf(MAX_LETTER_DOWNLOADS - nextCount));
                out.put("expiresAt", expiresAt.toInstant().toString());
                out.put("stm06DownloadPath", stm06DownloadPath);
                return out;
            }
        });
    }

    // =========================================================================
    // US-030 — sys.outbox_events Polling & Ack Relay (R27 ONLY)
    // =========================================================================

    public Map<String, Object> pollPendingOutbox(final Hrm07SecurityContext ctx, int limit) {
        if (!ctx.isServiceClient()) {
            throw new ProblemJson.ApiException(403, "HRM07_SERVICE_CLIENT_ONLY", "Forbidden",
                    "Only Service Client (R27) holding hrm07.outbox.consume may poll HRM-07 outbox events.");
        }
        final int safeLimit = Math.min(Math.max(limit, 1), 200);
        try {
            return core.getDb().withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Map<String, Object>>() {
                @Override
                public Map<String, Object> apply(Connection conn) throws SQLException {
                    List<Map<String, Object>> events = new ArrayList<Map<String, Object>>();
                    String sql = "SELECT id, aggregate_type, aggregate_id, event_type, payload::text, created_at " +
                            "FROM sys.outbox_events " +
                            "WHERE tenant_id = ? AND aggregate_type = 'EXIT_CASE' AND status = 'PENDING' " +
                            "ORDER BY created_at DESC LIMIT ?";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setObject(1, ctx.getTenantId());
                        ps.setInt(2, safeLimit);
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                Map<String, Object> row = new LinkedHashMap<String, Object>();
                                row.put("id", rs.getObject("id").toString());
                                row.put("aggregateType", rs.getString("aggregate_type"));
                                row.put("aggregateId", rs.getObject("aggregate_id").toString());
                                row.put("eventType", rs.getString("event_type"));
                                row.put("payload", JsonUtil.parseAny(rs.getString(5)));
                                row.put("createdAt", rs.getTimestamp("created_at").toInstant().toString());
                                events.add(row);
                            }
                        }
                    }
                    Map<String, Object> out = new LinkedHashMap<String, Object>();
                    out.put("events", events);
                    out.put("count", Integer.valueOf(events.size()));
                    return out;
                }
            });
        } catch (SQLException ex) {
            throw new ProblemJson.ApiException(500, "HRM07_DB_ERROR", "Internal Server Error", "Failed to poll outbox.");
        }
    }

    public Map<String, Object> ackOutboxEvent(final Hrm07SecurityContext ctx, final UUID eventId) {
        if (!ctx.isServiceClient()) {
            throw new ProblemJson.ApiException(403, "HRM07_SERVICE_CLIENT_ONLY", "Forbidden",
                    "Only Service Client (R27) holding hrm07.outbox.consume may acknowledge outbox events.");
        }
        try {
            return core.getDb().withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Map<String, Object>>() {
                @Override
                public Map<String, Object> apply(Connection conn) throws SQLException {
                    int updated;
                    try (PreparedStatement upd = conn.prepareStatement(
                            "UPDATE sys.outbox_events SET status = 'DISPATCHED', dispatched_at = now(), updated_at = now() " +
                            "WHERE tenant_id = ? AND id = ? AND aggregate_type = 'EXIT_CASE'")) {
                        upd.setObject(1, ctx.getTenantId());
                        upd.setObject(2, eventId);
                        updated = upd.executeUpdate();
                    }
                    if (updated == 0) {
                        throw new ProblemJson.ApiException(404, "HRM07_OUTBOX_EVENT_NOT_FOUND", "Not Found", "Outbox event not found.");
                    }
                    core.writeAudit(conn, ctx, "HRM07_OUTBOX_EVENT_ACKED", "OUTBOX_EVENT", eventId, "SUCCESS", "{}");
                    Map<String, Object> out = new LinkedHashMap<String, Object>();
                    out.put("eventId", eventId.toString());
                    out.put("status", "DISPATCHED");
                    return out;
                }
            });
        } catch (ProblemJson.ApiException ex) {
            throw ex;
        } catch (SQLException ex) {
            throw new ProblemJson.ApiException(500, "HRM07_DB_ERROR", "Internal Server Error", "Failed to ack outbox event.");
        }
    }

    // =========================================================================
    // US-033 — HRM-08 k-Anonymized Attrition Analytics Feed (k >= 3 suppressed)
    // =========================================================================

    public Map<String, Object> getAttritionAnalyticsSummary(final Hrm07SecurityContext ctx) {
        if (!ctx.isServiceClient() && !ctx.isHrManager() && !ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only HRM-08 Service Client (R27), HR Manager (R17), or Principal (R05) may read attrition analytics.");
        }
        try {
            return core.getDb().withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Map<String, Object>>() {
                @Override
                public Map<String, Object> apply(Connection conn) throws SQLException {
                    List<Map<String, Object>> byType = new ArrayList<Map<String, Object>>();
                    int suppressedTypeGroups = 0;
                    String sqlType = "SELECT college_id, separation_type, COUNT(*) AS cnt " +
                            "FROM hrm.exit_cases WHERE tenant_id = ? AND status = 'CLOSED_SEPARATED' " +
                            "GROUP BY college_id, separation_type";
                    try (PreparedStatement ps = conn.prepareStatement(sqlType)) {
                        ps.setObject(1, ctx.getTenantId());
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                long cnt = rs.getLong("cnt");
                                if (cnt < 3L) {
                                    suppressedTypeGroups++;
                                    continue;
                                }
                                Map<String, Object> row = new LinkedHashMap<String, Object>();
                                row.put("campusId", rs.getObject("college_id").toString());
                                row.put("separationType", rs.getString("separation_type"));
                                row.put("headcount", Long.valueOf(cnt));
                                byType.add(row);
                            }
                        }
                    }

                    List<Map<String, Object>> byReason = new ArrayList<Map<String, Object>>();
                    int suppressedReasonGroups = 0;
                    String sqlReason = "SELECT c.college_id, i.attrition_reason_code, COUNT(*) AS cnt " +
                            "FROM hrm.exit_interviews i JOIN hrm.exit_cases c ON c.id = i.exit_case_id AND c.tenant_id = i.tenant_id " +
                            "WHERE i.tenant_id = ? AND i.attrition_reason_code IS NOT NULL " +
                            "GROUP BY c.college_id, i.attrition_reason_code";
                    try (PreparedStatement ps = conn.prepareStatement(sqlReason)) {
                        ps.setObject(1, ctx.getTenantId());
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                long cnt = rs.getLong("cnt");
                                if (cnt < 3L) {
                                    suppressedReasonGroups++;
                                    continue;
                                }
                                Map<String, Object> row = new LinkedHashMap<String, Object>();
                                row.put("campusId", rs.getObject("college_id").toString());
                                row.put("attritionReasonCode", rs.getString("attrition_reason_code"));
                                row.put("headcount", Long.valueOf(cnt));
                                byReason.add(row);
                            }
                        }
                    }

                    Map<String, Object> out = new LinkedHashMap<String, Object>();
                    out.put("kAnonymityThreshold", Integer.valueOf(3));
                    out.put("bySeparationType", byType);
                    out.put("suppressedSeparationTypeGroups", Integer.valueOf(suppressedTypeGroups));
                    out.put("byAttritionReason", byReason);
                    out.put("suppressedAttritionReasonGroups", Integer.valueOf(suppressedReasonGroups));
                    return out;
                }
            });
        } catch (SQLException ex) {
            throw new ProblemJson.ApiException(500, "HRM07_DB_ERROR", "Internal Server Error", "Failed to compute attrition summary.");
        }
    }

    // =========================================================================
    // US-038 — Auditor (R28) & HR Manager (R17) Read-Only Compliance Audit Trail
    // =========================================================================

    public Map<String, Object> getComplianceAuditTrail(final Hrm07SecurityContext ctx, final UUID caseIdFilter, int limit) {
        if (!ctx.isAuditor() && !ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM07_AUDIT_READ_FORBIDDEN", "Forbidden",
                    "Only Auditor (R28) or HR Manager (R17) holding hrm07.audit.read may query the exit compliance audit trail.");
        }
        final int safeLimit = Math.min(Math.max(limit, 1), 250);
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> stageEvents = new ArrayList<Map<String, Object>>();
                String stageSql = caseIdFilter != null
                        ? "SELECT id, exit_case_id, from_status, to_status, actor_id, actor_role, action_code, reason_redacted, changed_at " +
                          "FROM hrm.exit_stage_history WHERE tenant_id = ? AND exit_case_id = ? ORDER BY changed_at DESC LIMIT ?"
                        : "SELECT id, exit_case_id, from_status, to_status, actor_id, actor_role, action_code, reason_redacted, changed_at " +
                          "FROM hrm.exit_stage_history WHERE tenant_id = ? ORDER BY changed_at DESC LIMIT ?";
                try (PreparedStatement ps = conn.prepareStatement(stageSql)) {
                    ps.setObject(1, ctx.getTenantId());
                    if (caseIdFilter != null) {
                        ps.setObject(2, caseIdFilter);
                        ps.setInt(3, safeLimit);
                    } else {
                        ps.setInt(2, safeLimit);
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("exitCaseId", rs.getObject("exit_case_id").toString());
                            row.put("fromStatus", rs.getString("from_status"));
                            row.put("toStatus", rs.getString("to_status"));
                            row.put("actorId", rs.getObject("actor_id") != null ? rs.getObject("actor_id").toString() : null);
                            row.put("actorRole", rs.getString("actor_role"));
                            row.put("actionCode", rs.getString("action_code"));
                            row.put("reasonRedacted", com.campx.hrm.exit.security.Hrm07SecurityMasker.maskSensitive(rs.getString("reason_redacted")));
                            row.put("changedAt", rs.getTimestamp("changed_at").toInstant().toString());
                            stageEvents.add(row);
                        }
                    }
                }

                List<Map<String, Object>> approvals = new ArrayList<Map<String, Object>>();
                String apprSql = caseIdFilter != null
                        ? "SELECT id, exit_case_id, approval_stage, decision, actor_id, actor_role, delegation_id, new_lwd, waived_days, buyout_recovery_days, decided_at " +
                          "FROM hrm.exit_approvals WHERE tenant_id = ? AND exit_case_id = ? ORDER BY decided_at DESC LIMIT ?"
                        : "SELECT id, exit_case_id, approval_stage, decision, actor_id, actor_role, delegation_id, new_lwd, waived_days, buyout_recovery_days, decided_at " +
                          "FROM hrm.exit_approvals WHERE tenant_id = ? ORDER BY decided_at DESC LIMIT ?";
                try (PreparedStatement ps = conn.prepareStatement(apprSql)) {
                    ps.setObject(1, ctx.getTenantId());
                    if (caseIdFilter != null) {
                        ps.setObject(2, caseIdFilter);
                        ps.setInt(3, safeLimit);
                    } else {
                        ps.setInt(2, safeLimit);
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("exitCaseId", rs.getObject("exit_case_id").toString());
                            row.put("approvalStage", rs.getString("approval_stage"));
                            row.put("decision", rs.getString("decision"));
                            row.put("actorId", rs.getObject("actor_id").toString());
                            row.put("actorRole", rs.getString("actor_role"));
                            row.put("delegationId", rs.getObject("delegation_id") != null ? rs.getObject("delegation_id").toString() : null);
                            row.put("approvedLwd", rs.getDate("new_lwd") != null ? rs.getDate("new_lwd").toString() : null);
                            row.put("waivedDays", rs.getObject("waived_days"));
                            row.put("buyoutRecoveryDays", rs.getObject("buyout_recovery_days"));
                            row.put("decidedAt", rs.getTimestamp("decided_at").toInstant().toString());
                            approvals.add(row);
                        }
                    }
                }

                List<Map<String, Object>> snapshots = new ArrayList<Map<String, Object>>();
                String snapSql = caseIdFilter != null
                        ? "SELECT id, exit_case_id, attempt_no, separation_type, approved_lwd, hrm01_final_status, handoff_status, closer_actor_id, closer_role, approver_actor_id, cadm02_revocation_ack_at, closed_at " +
                          "FROM hrm.exit_closure_snapshots WHERE tenant_id = ? AND exit_case_id = ? ORDER BY closed_at DESC LIMIT ?"
                        : "SELECT id, exit_case_id, attempt_no, separation_type, approved_lwd, hrm01_final_status, handoff_status, closer_actor_id, closer_role, approver_actor_id, cadm02_revocation_ack_at, closed_at " +
                          "FROM hrm.exit_closure_snapshots WHERE tenant_id = ? ORDER BY closed_at DESC LIMIT ?";
                try (PreparedStatement ps = conn.prepareStatement(snapSql)) {
                    ps.setObject(1, ctx.getTenantId());
                    if (caseIdFilter != null) {
                        ps.setObject(2, caseIdFilter);
                        ps.setInt(3, safeLimit);
                    } else {
                        ps.setInt(2, safeLimit);
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("exitCaseId", rs.getObject("exit_case_id").toString());
                            row.put("attemptNo", Integer.valueOf(rs.getInt("attempt_no")));
                            row.put("separationType", rs.getString("separation_type"));
                            row.put("approvedLwd", rs.getDate("approved_lwd").toString());
                            row.put("hrm01FinalStatus", rs.getString("hrm01_final_status"));
                            row.put("handoffStatus", rs.getString("handoff_status"));
                            row.put("closerActorId", rs.getObject("closer_actor_id").toString());
                            row.put("closerRole", rs.getString("closer_role"));
                            row.put("approverActorId", rs.getObject("approver_actor_id") != null ? rs.getObject("approver_actor_id").toString() : null);
                            row.put("cadm02RevocationAckAt", rs.getTimestamp("cadm02_revocation_ack_at") != null ? rs.getTimestamp("cadm02_revocation_ack_at").toInstant().toString() : null);
                            row.put("closedAt", rs.getTimestamp("closed_at").toInstant().toString());
                            snapshots.add(row);
                        }
                    }
                }

                List<Map<String, Object>> addenda = new ArrayList<Map<String, Object>>();
                String addSql = caseIdFilter != null
                        ? "SELECT id, exit_case_id, addendum_no, unit_code, recovery_amount, approver_1_id, approver_1_role, approver_2_id, approver_2_role, hrm05_addendum_ref, created_at " +
                          "FROM hrm.exit_post_closure_addenda WHERE tenant_id = ? AND exit_case_id = ? ORDER BY created_at DESC LIMIT ?"
                        : "SELECT id, exit_case_id, addendum_no, unit_code, recovery_amount, approver_1_id, approver_1_role, approver_2_id, approver_2_role, hrm05_addendum_ref, created_at " +
                          "FROM hrm.exit_post_closure_addenda WHERE tenant_id = ? ORDER BY created_at DESC LIMIT ?";
                try (PreparedStatement ps = conn.prepareStatement(addSql)) {
                    ps.setObject(1, ctx.getTenantId());
                    if (caseIdFilter != null) {
                        ps.setObject(2, caseIdFilter);
                        ps.setInt(3, safeLimit);
                    } else {
                        ps.setInt(2, safeLimit);
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("exitCaseId", rs.getObject("exit_case_id").toString());
                            row.put("addendumNo", Integer.valueOf(rs.getInt("addendum_no")));
                            row.put("unitCode", rs.getString("unit_code"));
                            row.put("recoveryAmount", rs.getBigDecimal("recovery_amount").toPlainString());
                            row.put("approver1Id", rs.getObject("approver_1_id").toString());
                            row.put("approver1Role", rs.getString("approver_1_role"));
                            row.put("approver2Id", rs.getObject("approver_2_id").toString());
                            row.put("approver2Role", rs.getString("approver_2_role"));
                            row.put("hrm05AddendumRef", rs.getString("hrm05_addendum_ref"));
                            row.put("createdAt", rs.getTimestamp("created_at").toInstant().toString());
                            addenda.add(row);
                        }
                    }
                }

                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("readOnly", Boolean.TRUE);
                out.put("e3NarrativesMasked", Boolean.TRUE);
                out.put("stageHistory", stageEvents);
                out.put("approvals", approvals);
                out.put("closureSnapshots", snapshots);
                out.put("postClosureAddenda", addenda);
                return out;
            }
        });
    }

    private static String generateHighEntropyToken() {
        byte[] buf = new byte[32];
        RNG.nextBytes(buf);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
    }

    private static String sha256Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format("%02x", Integer.valueOf(b & 0xff)));
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
