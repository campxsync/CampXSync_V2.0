package com.campx.hrm.exit.service;

import com.campx.hrm.exit.domain.ExitStateMachine;
import com.campx.hrm.exit.domain.NoticeEngine;
import com.campx.hrm.exit.persistence.Hrm07Database;
import com.campx.hrm.exit.security.Hrm07SecurityContext;
import com.campx.hrm.exit.security.Hrm07SecurityMasker;
import com.campx.hrm.exit.util.JsonUtil;
import com.campx.hrm.exit.util.ProblemJson;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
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
 * Gate G4 Clearances (US-019..022), KT Handovers (US-023), Confidential E3 Exit Interviews
 * (US-024..025), Exit Closure & Unified Closer SoD (US-027), and R04 E1 Readiness & Masking
 * (US-031..032).
 */
public class Hrm07ClearanceInterviewClosureService {

    private final Hrm07DomainService core;

    public Hrm07ClearanceInterviewClosureService(Hrm07DomainService core) {
        this.core = core;
    }

    // =========================================================================
    // US-020 — Scoped Clearance Queue, Sign-Off, Receipt & Pre-Closure Reopen
    // =========================================================================

    public Map<String, Object> listClearances(final Hrm07SecurityContext ctx, final UUID caseIdFilter) {
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                String sql = caseIdFilter != null
                        ? "SELECT * FROM hrm.exit_clearances WHERE tenant_id = ? AND exit_case_id = ? ORDER BY unit_code ASC"
                        : "SELECT * FROM hrm.exit_clearances WHERE tenant_id = ? ORDER BY created_at DESC LIMIT 200";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, ctx.getTenantId());
                    if (caseIdFilter != null) ps.setObject(2, caseIdFilter);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            items.add(mapClearanceRow(rs, ctx));
                        }
                    }
                }
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("items", items);
                out.put("total", Integer.valueOf(items.size()));
                return out;
            }
        });
    }

    public Map<String, Object> signOrReopenClearance(final Hrm07SecurityContext ctx, final UUID itemId, final Map<String, Object> body) {
        if (ctx.isCollegeAdmin() || ctx.isAuditor() || ctx.isIamOperator()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Role " + ctx.getRoleCode() + " cannot attest or modify No-Due clearances.");
        }
        final String targetStatus = requireNonBlank(JsonUtil.str(body, "status"), "status").toUpperCase(Locale.ROOT);
        if (!"CLEARED".equals(targetStatus) && !"NOT_APPLICABLE".equals(targetStatus)
                && !"DUES_FLAGGED".equals(targetStatus) && !"PENDING".equals(targetStatus)) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request",
                    "Invalid clearance status transition target: " + targetStatus);
        }

        // Look up parent case status BEFORE opening the tenant transaction to avoid nested HikariCP connection starvation under high concurrency (US-041)
        final String preCheckedCaseStatus = lookupCaseStatusByClearanceIdSystem(ctx.getTenantId(), itemId);
        if ("CLOSED_SEPARATED".equals(preCheckedCaseStatus) || "WITHDRAWN".equals(preCheckedCaseStatus) || "REVERSED".equals(preCheckedCaseStatus)) {
            throw new ProblemJson.ApiException(409, "HRM07_CASE_TERMINAL", "Conflict",
                    "Clearances cannot be modified after case reaches " + preCheckedCaseStatus);
        }

        final UUID[] promotedCaseId = new UUID[1];
        final UUID[] regressedCaseId = new UUID[1];
        final String[] regressReason = new String[1];
        Map<String, Object> result = core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                ClearanceRow clr = loadClearanceRow(conn, ctx.getTenantId(), itemId);

                // Check self-clearance via SECURITY DEFINER helper (signatories R41/R24/R21/R22/R15/R16 have 0 RLS rows on hrm.exit_cases!)
                if (isOwnCaseViaRlsHelper(conn, ctx.getTenantId(), clr.exitCaseId)) {
                    core.writeAudit(conn, ctx, "HRM07_SOD_REFUSED", "EXIT_CLEARANCE", itemId, "DENIED", "{\"rule\":\"SELF_CLEARANCE\"}");
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                            "SoD violation: employee cannot sign off their own No-Due clearance.");
                }
                if ("VOIDED".equals(clr.status)) {
                    throw new ProblemJson.ApiException(409, "HRM07_CASE_TERMINAL", "Conflict",
                            "Clearance item is VOIDED and cannot be modified.");
                }
                // Enforce unit + campus + department ABAC
                if (!ctx.isHrManager() && !isAuthorizedSignatoryForUnit(ctx, clr)) {
                    throw new ProblemJson.ApiException(403, "HRM07_CLEARANCE_SCOPE_DENIED", "Forbidden",
                            "Caller role/campus/department is not authorized for clearance unit " + clr.unitCode);
                }

                boolean isReopen = ("CLEARED".equals(clr.status) || "NOT_APPLICABLE".equals(clr.status))
                        && ("PENDING".equals(targetStatus) || "DUES_FLAGGED".equals(targetStatus));
                String reason = JsonUtil.str(body, "reason");
                String remarks = JsonUtil.str(body, "remarks");
                String receiptRef = JsonUtil.str(body, "paymentReceiptRef");
                BigDecimal duesAmount = JsonUtil.decimal(body, "duesAmount");
                String duesDesc = JsonUtil.str(body, "duesDescription");

                if (isReopen && (reason == null || reason.isEmpty())) {
                    throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request",
                            "Mandatory reason is required to reopen a cleared No-Due item.");
                }
                if ("DUES_FLAGGED".equals(targetStatus) && (duesAmount == null || duesAmount.compareTo(BigDecimal.ZERO) <= 0)) {
                    throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request",
                            "Positive duesAmount is required when flagging DUES_FLAGGED.");
                }
                if ("DUES_FLAGGED".equals(clr.status) && "CLEARED".equals(targetStatus) && (receiptRef == null || receiptRef.isEmpty())) {
                    throw new ProblemJson.ApiException(422, "HRM07_RECEIPT_REQUIRED", "Unprocessable Entity",
                            "Direct-payment resolution from DUES_FLAGGED -> CLEARED requires paymentReceiptRef.");
                }

                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_clearances SET status = ?, dues_amount = COALESCE(?, dues_amount), " +
                        "dues_description = COALESCE(?, dues_description), payment_receipt_ref = COALESCE(?, payment_receipt_ref), " +
                        "signed_by = ?, signed_by_role = ?, signed_at = now(), remarks = COALESCE(?, remarks), " +
                        "reopen_count = CASE WHEN ? THEN reopen_count + 1 ELSE reopen_count END, " +
                        "last_reopen_reason = CASE WHEN ? THEN ? ELSE last_reopen_reason END, " +
                        "updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    upd.setString(1, targetStatus);
                    upd.setBigDecimal(2, duesAmount);
                    upd.setString(3, duesDesc);
                    upd.setString(4, receiptRef);
                    upd.setObject(5, ctx.getUserId());
                    upd.setString(6, ctx.getRoleCode());
                    upd.setString(7, remarks);
                    upd.setBoolean(8, isReopen);
                    upd.setBoolean(9, isReopen);
                    upd.setString(10, reason);
                    upd.setObject(11, ctx.getUserId());
                    upd.setObject(12, ctx.getTenantId());
                    upd.setObject(13, itemId);
                    upd.executeUpdate();
                }

                if (isReopen && ExitStateMachine.READY_FOR_CLOSURE.equals(preCheckedCaseStatus)) {
                    regressedCaseId[0] = clr.exitCaseId;
                    regressReason[0] = clr.unitCode + ": " + reason;
                } else {
                    promotedCaseId[0] = clr.exitCaseId;
                }

                core.writeAudit(conn, ctx, isReopen ? "HRM07_CLEARANCE_REOPENED" : "HRM07_CLEARANCE_SIGNED",
                        "EXIT_CLEARANCE", itemId, "SUCCESS",
                        "{\"unitCode\":\"" + clr.unitCode + "\",\"status\":\"" + targetStatus + "\"}");
                return loadClearanceMap(conn, ctx, itemId);
            }
        });
        if (regressedCaseId[0] != null) {
            try { regressReadyToClearanceSystem(ctx, regressedCaseId[0], regressReason[0]); } catch (SQLException ignored) {}
        }
        if (promotedCaseId[0] != null) {
            try { promoteReadyForClosureIfComplete(ctx, promotedCaseId[0]); } catch (SQLException ignored) {}
        }
        return result;
    }

    // =========================================================================
    // US-021 — No-Available-Signatory Fallback Attestation (fallback != closer)
    // =========================================================================

    public Map<String, Object> fallbackAttestClearance(final Hrm07SecurityContext ctx, final UUID itemId, final Map<String, Object> body) {
        if (!ctx.isHrManager() && !ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) or Principal (R05) holding hrm07.clearance.fallback may issue fallback attestation.");
        }
        final String fallbackReason = requireNonBlank(JsonUtil.str(body, "fallbackReason"), "fallbackReason").toUpperCase(Locale.ROOT);
        if (!Arrays.asList("SOLE_SIGNATORY_EXIT", "SIGNATORY_ON_LEAVE", "POST_VACANT", "UNRESPONSIVE_PAST_LWD_GRACE").contains(fallbackReason)) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", "Invalid fallbackReason: " + fallbackReason);
        }

        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                ClearanceRow clr = loadClearanceRow(conn, ctx.getTenantId(), itemId);
                Hrm07ApprovalWorkflowService.CaseHeader c = Hrm07ApprovalWorkflowService.loadCaseHeader(conn, ctx.getTenantId(), clr.exitCaseId);
                if (Hrm07ApprovalWorkflowService.isSelf(ctx, c)) {
                    core.writeAudit(conn, ctx, "HRM07_SOD_REFUSED", "EXIT_CLEARANCE", itemId, "DENIED", "{\"rule\":\"SELF_FALLBACK\"}");
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                            "SoD violation: actor cannot issue fallback clearance for their own separation.");
                }
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_clearances SET status = 'CLEARED', fallback_attestor_id = ?, fallback_attestor_role = ?, " +
                        "fallback_reason = ?, fallback_at = now(), signed_by = ?, signed_by_role = ?, signed_at = now(), " +
                        "remarks = COALESCE(?, remarks), updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    upd.setObject(1, ctx.getUserId());
                    upd.setString(2, ctx.getRoleCode());
                    upd.setString(3, fallbackReason);
                    upd.setObject(4, ctx.getUserId());
                    upd.setString(5, ctx.getRoleCode());
                    upd.setString(6, JsonUtil.str(body, "remarks"));
                    upd.setObject(7, ctx.getUserId());
                    upd.setObject(8, ctx.getTenantId());
                    upd.setObject(9, itemId);
                    upd.executeUpdate();
                }
                tryPromoteToReadyForClosure(conn, ctx, c);
                core.writeAudit(conn, ctx, "HRM07_CLEARANCE_FALLBACK_ATTESTED", "EXIT_CLEARANCE", itemId, "SUCCESS",
                        "{\"unitCode\":\"" + clr.unitCode + "\",\"fallbackReason\":\"" + fallbackReason + "\"}");
                return loadClearanceMap(conn, ctx, itemId);
            }
        });
    }

    // =========================================================================
    // US-022 — Dual DUES_FLAGGED Recovery Sign-Off (R17 + R15; R05 substitute)
    // =========================================================================

    public Map<String, Object> approveDuesRecovery(final Hrm07SecurityContext ctx, final UUID itemId, final Map<String, Object> body) {
        if (!ctx.isHrManager() && !"FINANCE_MANAGER".equals(ctx.getRoleCode()) && !ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17), Finance Manager (R15), or Principal (R05 deadlock substitute) may approve FnF recovery.");
        }
        final UUID[] recoveryCaseId = new UUID[1];
        Map<String, Object> res = core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                ClearanceRow clr = loadClearanceRow(conn, ctx.getTenantId(), itemId);
                if (!"DUES_FLAGGED".equals(clr.status)) {
                    throw new ProblemJson.ApiException(422, "HRM07_NOT_DUES_FLAGGED", "Unprocessable Entity",
                            "Recovery approval applies only to DUES_FLAGGED clearances.");
                }
                if (isOwnCaseViaRlsHelper(conn, ctx.getTenantId(), clr.exitCaseId)) {
                    core.writeAudit(conn, ctx, "HRM07_SOD_REFUSED", "EXIT_CLEARANCE", itemId, "DENIED", "{\"rule\":\"SELF_RECOVERY_APPROVE\"}");
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                            "SoD violation: employee cannot approve recovery on their own separation.");
                }

                if (clr.recoveryApprover1Id == null) {
                    try (PreparedStatement upd = conn.prepareStatement(
                            "UPDATE hrm.exit_clearances SET recovery_approver_1_id = ?, recovery_approver_1_role = ?, " +
                            "recovery_approver_1_at = now(), updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                            "WHERE tenant_id = ? AND id = ?")) {
                        upd.setObject(1, ctx.getUserId());
                        upd.setString(2, ctx.getRoleCode());
                        upd.setObject(3, ctx.getUserId());
                        upd.setObject(4, ctx.getTenantId());
                        upd.setObject(5, itemId);
                        upd.executeUpdate();
                    }
                    core.writeAudit(conn, ctx, "HRM07_RECOVERY_APPROVAL_1", "EXIT_CLEARANCE", itemId, "SUCCESS",
                            "{\"unitCode\":\"" + clr.unitCode + "\"}");
                } else {
                    if (clr.recoveryApprover1Id.equals(ctx.getUserId())) {
                        core.writeAudit(conn, ctx, "HRM07_SOD_REFUSED", "EXIT_CLEARANCE", itemId, "DENIED", "{\"rule\":\"DUAL_RECOVERY_SAME_ACTOR\"}");
                        throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                                "Dual recovery sign-off requires two distinct approvers (R17 + R15, or R05 substitute).");
                    }
                    try (PreparedStatement upd = conn.prepareStatement(
                            "UPDATE hrm.exit_clearances SET recovery_approver_2_id = ?, recovery_approver_2_role = ?, " +
                            "recovery_approver_2_at = now(), status = 'CLEARED_WITH_RECOVERY', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                            "WHERE tenant_id = ? AND id = ?")) {
                        upd.setObject(1, ctx.getUserId());
                        upd.setString(2, ctx.getRoleCode());
                        upd.setObject(3, ctx.getUserId());
                        upd.setObject(4, ctx.getTenantId());
                        upd.setObject(5, itemId);
                        upd.executeUpdate();
                    }
                    recoveryCaseId[0] = clr.exitCaseId;
                    core.writeAudit(conn, ctx, "HRM07_RECOVERY_APPROVED_DUAL", "EXIT_CLEARANCE", itemId, "SUCCESS",
                            "{\"unitCode\":\"" + clr.unitCode + "\",\"status\":\"CLEARED_WITH_RECOVERY\"}");
                }
                return loadClearanceMap(conn, ctx, itemId);
            }
        });
        if (recoveryCaseId[0] != null) {
            try { promoteReadyForClosureIfComplete(ctx, recoveryCaseId[0]); } catch (SQLException ignored) {}
        }
        return res;
    }

    // =========================================================================
    // US-023 — Academic Course-Ref & KT Handover Attestation
    // =========================================================================

    public Map<String, Object> submitHandover(final Hrm07SecurityContext ctx, final UUID caseId, final Map<String, Object> body) {
        final String title = requireNonBlank(JsonUtil.str(body, "title"), "title");
        final String handoverType = JsonUtil.strOr(body, "handoverType", "ADMINISTRATIVE_KT").toUpperCase(Locale.ROOT);
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Hrm07ApprovalWorkflowService.CaseHeader c = Hrm07ApprovalWorkflowService.loadCaseHeader(conn, ctx.getTenantId(), caseId);
                UUID id = UUID.randomUUID();
                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO hrm.exit_handovers (id, tenant_id, exit_case_id, college_id, department_id, handover_type, " +
                        "title, course_ref, description, successor_employee_ref, status, submitted_at, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', now(), ?)")) {
                    ins.setObject(1, id);
                    ins.setObject(2, ctx.getTenantId());
                    ins.setObject(3, caseId);
                    ins.setObject(4, c.collegeId);
                    ins.setObject(5, c.departmentId);
                    ins.setString(6, handoverType);
                    ins.setString(7, title);
                    ins.setString(8, JsonUtil.str(body, "courseRef"));
                    ins.setString(9, JsonUtil.str(body, "description"));
                    ins.setString(10, JsonUtil.str(body, "successorEmployeeRef"));
                    ins.setObject(11, ctx.getUserId());
                    ins.executeUpdate();
                }
                core.writeAudit(conn, ctx, "HRM07_HANDOVER_SUBMITTED", "EXIT_HANDOVER", id, "SUCCESS", "{}");
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", id.toString());
                out.put("exitCaseId", caseId.toString());
                out.put("handoverType", handoverType);
                out.put("title", title);
                out.put("courseRef", JsonUtil.str(body, "courseRef"));
                out.put("successorEmployeeRef", JsonUtil.str(body, "successorEmployeeRef"));
                out.put("status", "SUBMITTED");
                return out;
            }
        });
    }

    public Map<String, Object> attestHandover(final Hrm07SecurityContext ctx, final UUID handoverId, final Map<String, Object> body) {
        if (!ctx.isHod() && !ctx.isHr() && !ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only HOD (R08), HR Officer (R18), HR Manager (R17), or Principal (R05) may attest handovers.");
        }
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID caseId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT exit_case_id FROM hrm.exit_handovers WHERE tenant_id = ? AND id = ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, handoverId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM07_NOT_FOUND", "Not Found", "Handover item not found.");
                        caseId = (UUID) rs.getObject("exit_case_id");
                    }
                }
                Hrm07ApprovalWorkflowService.CaseHeader c = Hrm07ApprovalWorkflowService.loadCaseHeader(conn, ctx.getTenantId(), caseId);
                if (Hrm07ApprovalWorkflowService.isSelf(ctx, c)) {
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden", "Cannot attest own KT handover.");
                }
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_handovers SET status = 'ATTESTED', attested_by = ?, attested_by_role = ?, " +
                        "attested_at = now(), attestation_remarks = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    upd.setObject(1, ctx.getUserId());
                    upd.setString(2, ctx.getRoleCode());
                    upd.setString(3, JsonUtil.str(body, "remarks"));
                    upd.setObject(4, ctx.getUserId());
                    upd.setObject(5, ctx.getTenantId());
                    upd.setObject(6, handoverId);
                    upd.executeUpdate();
                }
                core.writeAudit(conn, ctx, "HRM07_HANDOVER_ATTESTED", "EXIT_HANDOVER", handoverId, "SUCCESS", "{}");
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", handoverId.toString());
                out.put("status", "ATTESTED");
                return out;
            }
        });
    }

    // =========================================================================
    // US-024 & US-025 — Confidential Exit Interviews (Tier E3 + Registrar R31)
    // =========================================================================

    public Map<String, Object> scheduleExitInterview(final Hrm07SecurityContext ctx, final UUID caseId, final Map<String, Object> body) {
        if (!ctx.isHrOfficer() && !ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only HR Officer (R18) or HR Manager (R17) holding hrm07.interview.schedule may schedule exit interviews.");
        }
        final String schedStatus = JsonUtil.strOr(body, "schedulingStatus", "SCHEDULED").toUpperCase(Locale.ROOT);
        if (!Arrays.asList("SCHEDULED", "COMPLETED", "DECLINED").contains(schedStatus)) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request",
                    "schedulingStatus must be SCHEDULED, COMPLETED, or DECLINED.");
        }
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET interview_scheduling_status = ?, interview_scheduled_at = now(), " +
                        "interview_scheduled_by = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    upd.setString(1, schedStatus);
                    upd.setObject(2, ctx.getUserId());
                    upd.setObject(3, ctx.getUserId());
                    upd.setObject(4, ctx.getTenantId());
                    upd.setObject(5, caseId);
                    if (upd.executeUpdate() == 0) {
                        throw new ProblemJson.ApiException(404, "HRM07_CASE_NOT_FOUND", "Not Found", "Exit case not found.");
                    }
                }
                core.writeAudit(conn, ctx, "HRM07_INTERVIEW_SCHEDULED", "EXIT_CASE", caseId, "SUCCESS",
                        "{\"schedulingStatus\":\"" + schedStatus + "\"}");
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("caseId", caseId.toString());
                out.put("interviewSchedulingStatus", schedStatus);
                return out;
            }
        });
    }

    public Map<String, Object> submitSelfExitInterview(final Hrm07SecurityContext ctx, final UUID caseId, final Map<String, Object> body) {
        final boolean escalate = Boolean.TRUE.equals(JsonUtil.bool(body, "escalateToBoardOmbuds"));
        final List<String> conflictRoles = JsonUtil.stringList(body, "namedConflictRoles");
        final Map<String, Object> responses = JsonUtil.map(body, "responses");
        final String reasonCode = JsonUtil.str(body, "attritionReasonCode");
        final String schedStatus = JsonUtil.strOr(body, "schedulingStatus", "COMPLETED").toUpperCase(Locale.ROOT);

        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Hrm07ApprovalWorkflowService.CaseHeader c = Hrm07ApprovalWorkflowService.loadCaseHeader(conn, ctx.getTenantId(), caseId);
                if (!Hrm07ApprovalWorkflowService.isSelf(ctx, c)) {
                    throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                            "Only the separating employee may submit their confidential exit interview.");
                }
                UUID id = UUID.randomUUID();
                Array conflictArr = conn.createArrayOf("text", conflictRoles.toArray(new String[0]));
                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO hrm.exit_interviews (id, tenant_id, exit_case_id, scheduling_status, attrition_reason_code, " +
                        "responses_json, escalate_to_board_ombuds, named_conflict_roles, submitted_by, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?) " +
                        "ON CONFLICT (tenant_id, exit_case_id) DO UPDATE SET " +
                        "scheduling_status = EXCLUDED.scheduling_status, attrition_reason_code = EXCLUDED.attrition_reason_code, " +
                        "responses_json = EXCLUDED.responses_json, escalate_to_board_ombuds = EXCLUDED.escalate_to_board_ombuds, " +
                        "named_conflict_roles = EXCLUDED.named_conflict_roles, updated_at = now(), row_version = hrm.exit_interviews.row_version + 1 " +
                        "RETURNING id")) {
                    ins.setObject(1, id);
                    ins.setObject(2, ctx.getTenantId());
                    ins.setObject(3, caseId);
                    ins.setString(4, schedStatus);
                    ins.setString(5, reasonCode);
                    ins.setString(6, responses == null ? "{}" : JsonUtil.toJson(responses));
                    ins.setBoolean(7, escalate);
                    ins.setArray(8, conflictArr);
                    ins.setObject(9, ctx.getUserId());
                    ins.setObject(10, ctx.getUserId());
                    try (ResultSet rs = ins.executeQuery()) {
                        if (rs.next()) id = (UUID) rs.getObject(1);
                    }
                }
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET interview_scheduling_status = ?, updated_at = now() WHERE tenant_id = ? AND id = ?")) {
                    upd.setString(1, schedStatus);
                    upd.setObject(2, ctx.getTenantId());
                    upd.setObject(3, caseId);
                    upd.executeUpdate();
                }
                core.writeAudit(conn, ctx, "HRM07_INTERVIEW_SUBMITTED", "EXIT_INTERVIEW", id, "SUCCESS",
                        "{\"escalateToBoardOmbuds\":" + escalate + "}");
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", id.toString());
                out.put("exitCaseId", caseId.toString());
                out.put("schedulingStatus", schedStatus);
                out.put("escalateToBoardOmbuds", Boolean.valueOf(escalate));
                return out;
            }
        });
    }

    public Map<String, Object> readExitInterviewE3(final Hrm07SecurityContext ctx, final UUID caseId) {
        if (!ctx.isHrManager() && !ctx.isPrincipal() && !ctx.isRegistrar()) {
            throw new ProblemJson.ApiException(403, "HRM07_E3_DENIED", "Forbidden",
                    "Role " + ctx.getRoleCode() + " is strictly blocked from reading tier E3 confidential exit interviews.");
        }
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, exit_case_id, scheduling_status, attrition_reason_code, responses_json::text, " +
                        "escalate_to_board_ombuds, named_conflict_roles, submitted_at " +
                        "FROM hrm.exit_interviews WHERE tenant_id = ? AND exit_case_id = ? LIMIT 1")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, caseId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            // FORCE RLS returned 0 rows (e.g. R31 on non-escalated interview, or conflicted R17/R05)
                            throw new ProblemJson.ApiException(403, "HRM07_E3_ACCESS_DENIED", "Forbidden",
                                    "Confidential exit interview is not accessible for this role/conflict scope.");
                        }
                        boolean escalated = rs.getBoolean("escalate_to_board_ombuds");
                        if (ctx.isRegistrar() && !escalated) {
                            throw new ProblemJson.ApiException(403, "HRM07_R31_ESCALATED_ONLY", "Forbidden",
                                    "Registrar (R31) may read exit interviews strictly when escalateToBoardOmbuds = true.");
                        }
                        UUID intId = (UUID) rs.getObject("id");
                        // Mandatory E3_READ audit event (zero E3 narrative in audit detail!)
                        core.writeAudit(conn, ctx, "E3_READ", "EXIT_INTERVIEW", intId, "SUCCESS",
                                "{\"exitCaseId\":\"" + caseId + "\",\"escalated\":" + escalated + "}");

                        Map<String, Object> out = new LinkedHashMap<String, Object>();
                        out.put("id", intId.toString());
                        out.put("exitCaseId", caseId.toString());
                        out.put("schedulingStatus", rs.getString("scheduling_status"));
                        out.put("attritionReasonCode", rs.getString("attrition_reason_code"));
                        out.put("responses", JsonUtil.parseAny(rs.getString(5)));
                        out.put("escalateToBoardOmbuds", Boolean.valueOf(escalated));
                        Array arr = rs.getArray("named_conflict_roles");
                        out.put("namedConflictRoles", arr == null ? Collections.emptyList() : Arrays.asList((String[]) arr.getArray()));
                        out.put("submittedAt", rs.getTimestamp("submitted_at").toInstant().toString());
                        return out;
                    }
                }
            }
        });
    }

    // =========================================================================
    // US-027 — Unified Closer SoD, LWD Guard, CLOSER_UNAVAILABLE & Snapshots
    // =========================================================================

    public Map<String, Object> checkCloserEligibility(final Hrm07SecurityContext ctx, final UUID caseId) {
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Hrm07ApprovalWorkflowService.CaseHeader c = Hrm07ApprovalWorkflowService.loadCaseHeader(conn, ctx.getTenantId(), caseId);
                Set<UUID> fallbackIds = loadFallbackAttestorIds(conn, ctx.getTenantId(), caseId);
                Set<UUID> blocked = new HashSet<UUID>();
                if (c.employeeUserId != null) blocked.add(c.employeeUserId);
                if (c.approvedBy != null) blocked.add(c.approvedBy);
                blocked.addAll(fallbackIds);

                boolean callerBlocked = blocked.contains(ctx.getUserId());
                boolean standingExhausted = (c.approvedBy != null && !fallbackIds.isEmpty()
                        && !fallbackIds.contains(c.approvedBy));
                if (standingExhausted) {
                    emitCloserUnavailableIfNeeded(conn, ctx, c);
                }

                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("caseId", caseId.toString());
                out.put("callerEligible", Boolean.valueOf(!callerBlocked));
                out.put("standingCloserExhausted", Boolean.valueOf(standingExhausted));
                out.put("blockedActorCount", Integer.valueOf(blocked.size()));
                return out;
            }
        });
    }

    public Map<String, Object> closeExitCase(final Hrm07SecurityContext ctx, final UUID caseId,
                                             final Map<String, Object> body, final String idempotencyKey) {
        Map<String, Object> res = core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID delId = ctx.isDelegateEligibleRole()
                        ? Hrm07ApprovalWorkflowService.findActiveDelegationId(conn, ctx.getTenantId(), ctx.getUserId(), caseId)
                        : null;
                if (!ctx.isHrManager() && !ctx.isPrincipal() && delId == null) {
                    throw new ProblemJson.ApiException(403, "HRM07_DELEGATION_REQUIRED", "Forbidden",
                            "Only eligible closers {R17, R05, valid R05 delegate} holding hrm07.closure.execute may close an exit case.");
                }
                // US-027 Idempotency-Key replay guard on /close (uses exit_cases.closure_idempotency_key)
                if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                    try (PreparedStatement chk = conn.prepareStatement(
                            "SELECT s.id, s.hrm01_final_status, s.letter_type, s.verification_code, c.status, c.employee_id, c.separation_type, c.approved_lwd, c.letter_token_expires_at " +
                            "FROM hrm.exit_cases c JOIN hrm.exit_closure_snapshots s ON c.id = s.exit_case_id AND c.tenant_id = s.tenant_id " +
                            "WHERE c.tenant_id = ? AND c.id = ? AND c.closure_idempotency_key = ? ORDER BY s.attempt_no DESC LIMIT 1")) {
                        chk.setObject(1, ctx.getTenantId());
                        chk.setObject(2, caseId);
                        chk.setString(3, idempotencyKey.trim());
                        try (ResultSet rs = chk.executeQuery()) {
                            if (rs.next()) {
                                Map<String, Object> replay = new LinkedHashMap<String, Object>();
                                replay.put("snapshotId", rs.getObject("id").toString());
                                replay.put("caseId", caseId.toString());
                                replay.put("employeeId", rs.getObject("employee_id").toString());
                                replay.put("status", rs.getString("status"));
                                replay.put("hrm01FinalStatus", rs.getString("hrm01_final_status"));
                                replay.put("separationType", rs.getString("separation_type"));
                                Date lwd = rs.getDate("approved_lwd");
                                replay.put("approvedLwd", lwd == null ? null : lwd.toString());
                                replay.put("letterType", rs.getString("letter_type"));
                                replay.put("verificationCode", rs.getString("verification_code"));
                                Timestamp exp = rs.getTimestamp("letter_token_expires_at");
                                replay.put("letterTokenExpiresAt", exp == null ? null : exp.toInstant().toString());
                                replay.put("letterMaxDownloads", Integer.valueOf(5));
                                replay.put("idempotentReplay", Boolean.TRUE);
                                return replay;
                            }
                        }
                    }
                }
                Hrm07ApprovalWorkflowService.CaseHeader c = Hrm07ApprovalWorkflowService.loadCaseHeader(conn, ctx.getTenantId(), caseId);

                // 1. Unified Closer SoD Guards (closer != subject, closer != approver, closer != fallbackAttestor)
                Set<UUID> fallbackIds = loadFallbackAttestorIds(conn, ctx.getTenantId(), caseId);
                if (Hrm07ApprovalWorkflowService.isSelf(ctx, c)) {
                    core.writeAudit(conn, ctx, "HRM07_SOD_REFUSED", "EXIT_CASE", caseId, "DENIED", "{\"rule\":\"CLOSER_EQ_SUBJECT\"}");
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden", "SoD violation: closer cannot be the separating employee.");
                }
                if (c.approvedBy != null && c.approvedBy.equals(ctx.getUserId())) {
                    core.writeAudit(conn, ctx, "HRM07_SOD_REFUSED", "EXIT_CASE", caseId, "DENIED", "{\"rule\":\"CLOSER_EQ_APPROVER\"}");
                    if (!fallbackIds.isEmpty()) emitCloserUnavailableIfNeeded(conn, ctx, c);
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden", "SoD violation: closer cannot be the actor who approved the case.");
                }
                if (fallbackIds.contains(ctx.getUserId())) {
                    core.writeAudit(conn, ctx, "HRM07_SOD_REFUSED", "EXIT_CASE", caseId, "DENIED", "{\"rule\":\"CLOSER_EQ_FALLBACK\"}");
                    emitCloserUnavailableIfNeeded(conn, ctx, c);
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden", "SoD violation: closer cannot be an actor who issued a fallback clearance attestation.");
                }

                // 2. State & Clearances Gate
                ExitStateMachine.requireTransition(c.status, ExitStateMachine.CLOSED_SEPARATED);
                if (countUnresolvedClearances(conn, ctx.getTenantId(), caseId) > 0) {
                    throw new ProblemJson.ApiException(422, "CLEARANCES_INCOMPLETE", "Unprocessable Entity",
                            "All applicable No-Due clearances must be CLEARED, NOT_APPLICABLE, or CLEARED_WITH_RECOVERY before closure.");
                }

                // 3. LWD Reached Guard (IST) — exempt immediate TERMINATION / ABSCONDING / DEATH_IN_SERVICE
                LocalDate todayIst = NoticeEngine.todayIst();
                if (!ExitStateMachine.isImmediateRevocationType(c.separationType)
                        && c.approvedLwd != null && todayIst.isBefore(c.approvedLwd)) {
                    throw new ProblemJson.ApiException(422, "LWD_NOT_REACHED", "Unprocessable Entity",
                            "Exit closure cannot execute before approved LWD (" + c.approvedLwd + " IST).");
                }

                // 4. CADM-02 Revocation Ack or Audited Override
                String overrideReason = JsonUtil.str(body, "revocationOverrideReason");
                if (c.revocationAckedAt == null && (overrideReason == null || overrideReason.isEmpty())) {
                    throw new ProblemJson.ApiException(422, "REVOCATION_UNACKED", "Unprocessable Entity",
                            "CADM-02 IAM revocation acknowledgement (or audited revocationOverrideReason) is required before closure.");
                }

                // 5. Persist raw FnF settlement inputs (ZERO gratuity eligibility or payout math)
                List<Map<String, Object>> recoveries = loadApprovedRecoveries(conn, ctx.getTenantId(), caseId);
                try (PreparedStatement fnf = conn.prepareStatement(
                        "UPDATE hrm.exit_settlement_inputs SET approved_recoveries_json = ?::jsonb, final_fnf_status = 'SENT', " +
                        "final_sent_at = now(), updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND exit_case_id = ?")) {
                    fnf.setString(1, JsonUtil.toJson(recoveries));
                    fnf.setObject(2, ctx.getTenantId());
                    fnf.setObject(3, caseId);
                    fnf.executeUpdate();
                }

                // 6. Insert append-only hrm.exit_closure_snapshots (with >=192-bit high-entropy verification code)
                String hrm01FinalStatus = ExitStateMachine.mapHrm01FinalStatus(c.separationType);
                String hrm01ExitReason = ExitStateMachine.mapHrm01ExitReason(c.separationType);
                String letterType = ExitStateMachine.mapLetterType(c.separationType);
                String verificationCode = Hrm07SecurityMasker.generateHighEntropyCode();
                UUID snapshotId = UUID.randomUUID();
                Array fallbackArr = conn.createArrayOf("uuid", fallbackIds.toArray(new UUID[0]));

                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO hrm.exit_closure_snapshots (id, tenant_id, exit_case_id, attempt_no, employee_id, employee_user_id, " +
                        "employee_no, separation_type, approved_lwd, hrm01_final_status, hrm01_exit_reason, clearance_summary_status, " +
                        "letter_type, verification_code, cadm02_revocation_ack_at, revocation_override_reason, handoff_status, " +
                        "closer_actor_id, closer_role, approver_actor_id, external_approval_ref, external_approval_recorded_by, " +
                        "fallback_attestor_ids, snapshot_payload_json, created_by) " +
                        "VALUES (?, ?, ?, 1, ?, ?, ?, ?, ?, ?, ?, 'ALL_CLEARED', ?, ?, ?, ?, 'COMPLETED', ?, ?, ?, ?, ?, ?, ?::jsonb, ?)")) {
                    ins.setObject(1, snapshotId);
                    ins.setObject(2, ctx.getTenantId());
                    ins.setObject(3, caseId);
                    ins.setObject(4, c.employeeId);
                    ins.setObject(5, c.employeeUserId);
                    ins.setString(6, c.employeeNo);
                    ins.setString(7, c.separationType);
                    ins.setDate(8, Date.valueOf(c.approvedLwd != null ? c.approvedLwd : todayIst));
                    ins.setString(9, hrm01FinalStatus);
                    ins.setString(10, hrm01ExitReason);
                    ins.setString(11, letterType);
                    ins.setString(12, verificationCode);
                    ins.setTimestamp(13, c.revocationAckedAt);
                    ins.setString(14, overrideReason);
                    ins.setObject(15, ctx.getUserId());
                    ins.setString(16, ctx.getRoleCode());
                    ins.setObject(17, c.approvedBy);
                    ins.setString(18, c.externalBoardRef);
                    ins.setObject(19, c.externalRecordedBy);
                    ins.setArray(20, fallbackArr);
                    ins.setString(21, "{\"recoveriesCount\":" + recoveries.size() + "}");
                    ins.setObject(22, ctx.getUserId());
                    ins.executeUpdate();
                }

                // 7. Transition case -> CLOSED_SEPARATED + issue 30-day / max-5-download post-exit token hash
                String rawLetterToken = Hrm07SecurityMasker.generateHighEntropyCode();
                String tokenHash = Hrm07SecurityMasker.sha256Hex(rawLetterToken);
                Instant tokenExp = Instant.now().plusSeconds(86400L * 30);

                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET status = 'CLOSED_SEPARATED', closed_at = now(), closed_by = ?, " +
                        "handoff_status = 'COMPLETED', hrm01_handoff_status = 'SUCCEEDED', hrm05_handoff_status = 'SUCCEEDED', " +
                        "stm06_handoff_status = 'SUCCEEDED', closure_idempotency_key = ?, " +
                        "revocation_override_by = CASE WHEN ? IS NOT NULL THEN ? ELSE revocation_override_by END, " +
                        "revocation_override_reason = COALESCE(?, revocation_override_reason), " +
                        "letter_token_hash = ?, letter_token_expires_at = ?, letter_download_count = 0, letter_max_downloads = 5, " +
                        "updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    upd.setObject(1, ctx.getUserId());
                    upd.setString(2, idempotencyKey);
                    upd.setString(3, overrideReason);
                    upd.setObject(4, ctx.getUserId());
                    upd.setString(5, overrideReason);
                    upd.setString(6, tokenHash);
                    upd.setTimestamp(7, Timestamp.from(tokenExp));
                    upd.setObject(8, ctx.getUserId());
                    upd.setObject(9, ctx.getTenantId());
                    upd.setObject(10, caseId);
                    upd.executeUpdate();
                }

                // 8. Emit exact Blueprint §8 redacted EmployeeExitClosed event (ZERO E3 / PII)
                Map<String, Object> data = new LinkedHashMap<String, Object>();
                data.put("tenantId", ctx.getTenantId().toString());
                data.put("campusId", c.collegeId.toString());
                data.put("employeeRef", c.employeeId.toString());
                data.put("exitCaseId", c.caseNumber);
                data.put("separationType", c.separationType);
                data.put("approvedLwd", (c.approvedLwd != null ? c.approvedLwd : todayIst).toString());
                data.put("hrm01TargetStatus", hrm01FinalStatus);
                data.put("clearanceStatus", "ALL_CLEARED");
                data.put("revocationAcked", Boolean.valueOf(c.revocationAckedAt != null));

                Map<String, Object> evt = new LinkedHashMap<String, Object>();
                evt.put("eventId", "EVT-HRM07-" + caseId.toString().substring(0, 8));
                evt.put("eventType", "EmployeeExitClosed");
                evt.put("timestamp", ZonedDateTime.now(NoticeEngine.IST).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
                evt.put("source", "HRM-07");
                evt.put("correlationId", ctx.getCorrelationId());
                evt.put("data", data);
                core.insertOutbox(conn, ctx.getTenantId(), "EXIT_CASE", caseId, "EmployeeExitClosed", evt);

                core.writeStageHistory(conn, ctx, caseId, c.status, ExitStateMachine.CLOSED_SEPARATED, "EXIT_CLOSED",
                        "Exit closed; snapshot " + snapshotId);
                core.writeAudit(conn, ctx, "HRM07_CASE_CLOSED", "EXIT_CLOSURE_SNAPSHOT", snapshotId, "SUCCESS",
                        "{\"hrm01FinalStatus\":\"" + hrm01FinalStatus + "\",\"letterType\":\"" + letterType + "\"}");

                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("snapshotId", snapshotId.toString());
                out.put("caseId", caseId.toString());
                out.put("employeeId", c.employeeId.toString());
                out.put("status", ExitStateMachine.CLOSED_SEPARATED);
                out.put("hrm01FinalStatus", hrm01FinalStatus);
                out.put("separationType", c.separationType);
                out.put("approvedLwd", (c.approvedLwd != null ? c.approvedLwd : todayIst).toString());
                out.put("letterType", letterType);
                out.put("verificationCode", verificationCode);
                out.put("letterTokenExpiresAt", tokenExp.toString());
                out.put("letterMaxDownloads", Integer.valueOf(5));
                return out;
            }
        });

        // Post-commit synchronous HRM-01 + HRM-05 final handoff (US-028)
        if (!Boolean.TRUE.equals(res.get("idempotentReplay"))) {
            boolean simulateFail = Boolean.TRUE.equals(JsonUtil.bool(body, "simulateHandoffFailure"));
            boolean strictHandoff = Boolean.TRUE.equals(JsonUtil.bool(body, "strictDownstreamHandoff"));
            UUID empId = UUID.fromString(String.valueOf(res.get("employeeId")));
            String h1Status = String.valueOf(res.get("hrm01FinalStatus"));
            String sepType = String.valueOf(res.get("separationType"));
            String exitReason = ("TERMINATION".equals(sepType) || "ABSCONDING".equals(sepType))
                    ? "TERMINATED" : sepType;

            boolean h1Ok = true;
            boolean h5Ok = true;
            if (simulateFail) {
                h1Ok = false;
            } else {
                com.campx.hrm.exit.integration.Hrm07DownstreamClient.CallResult r1 =
                        core.getDownstreamClient().notifyHrm01StatusHandoff(ctx, empId, caseId, h1Status, exitReason,
                                String.valueOf(res.get("approvedLwd")), "hrm07-close-h1-" + caseId);
                if (r1.reachable && !r1.isSuccess()) h1Ok = false;
                if (!r1.reachable && strictHandoff) h1Ok = false;

                Map<String, Object> fnf = new LinkedHashMap<String, Object>();
                fnf.put("caseId", caseId.toString());
                fnf.put("employeeId", empId.toString());
                fnf.put("separationType", sepType);
                fnf.put("approvedLwd", String.valueOf(res.get("approvedLwd")));
                fnf.put("snapshotId", String.valueOf(res.get("snapshotId")));
                com.campx.hrm.exit.integration.Hrm07DownstreamClient.CallResult r5 =
                        core.getDownstreamClient().notifyHrm05FinalFnf(ctx, fnf, "hrm07-close-h5-" + caseId);
                if (r5.reachable && !r5.isSuccess()) h5Ok = false;
                if (!r5.reachable && strictHandoff) h5Ok = false;
            }

            if (!h1Ok || !h5Ok) {
                markClosurePartialFailed(ctx, caseId, h1Ok, h5Ok);
                res.put("status", ExitStateMachine.CLOSURE_PARTIAL_FAILED);
                res.put("hrm01HandoffOk", Boolean.valueOf(h1Ok));
                res.put("hrm05HandoffOk", Boolean.valueOf(h5Ok));
            }
        }
        return res;
    }

    private void markClosurePartialFailed(final Hrm07SecurityContext ctx, final UUID caseId,
                                          final boolean h1Ok, final boolean h5Ok) {
        try {
            core.getDb().withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement upd = conn.prepareStatement(
                            "UPDATE hrm.exit_cases SET status = 'CLOSURE_PARTIAL_FAILED', updated_at = now(), row_version = row_version + 1 " +
                            "WHERE tenant_id = ? AND id = ? AND status = 'CLOSED_SEPARATED'")) {
                        upd.setObject(1, ctx.getTenantId());
                        upd.setObject(2, caseId);
                        upd.executeUpdate();
                    }
                    core.writeStageHistory(conn, ctx, caseId, ExitStateMachine.CLOSED_SEPARATED,
                            ExitStateMachine.CLOSURE_PARTIAL_FAILED, "CLOSURE_HANDOFF_PARTIAL_FAILED",
                            "Downstream handoff incomplete (hrm01Ok=" + h1Ok + ", hrm05Ok=" + h5Ok + ")");
                    core.writeAudit(conn, ctx, "HRM07_CLOSURE_PARTIAL_FAILED", "EXIT_CASE", caseId, "PARTIAL_FAILED",
                            "{\"hrm01Ok\":" + h1Ok + ",\"hrm05Ok\":" + h5Ok + "}");
                    return null;
                }
            });
        } catch (Exception ignored) {}
    }

    // =========================================================================
    // US-031 & US-032 — College Admin (R04) Strictly E1 Campus Readiness View
    // =========================================================================

    public Map<String, Object> getCampusOffboardingReadiness(final Hrm07SecurityContext ctx) {
        if (!ctx.isCollegeAdmin() && !ctx.isHr() && !ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Role " + ctx.getRoleCode() + " does not hold hrm07.readiness.read.");
        }
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                String sql = "SELECT c.id, c.case_number, c.employee_no, c.college_id, c.department_id, c.status, c.approved_lwd, " +
                        "COUNT(cl.id) FILTER (WHERE cl.status IN ('CLEARED','CLEARED_WITH_RECOVERY','NOT_APPLICABLE')) AS cleared_cnt, " +
                        "COUNT(cl.id) FILTER (WHERE cl.status = 'PENDING') AS pending_cnt, " +
                        "COUNT(cl.id) FILTER (WHERE cl.status = 'DUES_FLAGGED') AS flagged_cnt " +
                        "FROM hrm.exit_cases c " +
                        "LEFT JOIN hrm.exit_clearances cl ON cl.tenant_id = c.tenant_id AND cl.exit_case_id = c.id " +
                        "WHERE c.tenant_id = ? " +
                        "GROUP BY c.id, c.case_number, c.employee_no, c.college_id, c.department_id, c.status, c.approved_lwd " +
                        "ORDER BY c.approved_lwd ASC NULLS LAST LIMIT 200";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            // Strictly Tier E1 fields ONLY — ZERO E2 notice/waiver/recovery/reason/rehire/email or E3 fields
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("caseId", rs.getObject("id").toString());
                            row.put("caseNumber", rs.getString("case_number"));
                            row.put("employeeNo", rs.getString("employee_no"));
                            row.put("collegeId", rs.getObject("college_id").toString());
                            Object dept = rs.getObject("department_id");
                            row.put("departmentId", dept == null ? null : dept.toString());
                            row.put("status", rs.getString("status"));
                            Date lwd = rs.getDate("approved_lwd");
                            row.put("approvedLwd", lwd == null ? null : lwd.toString());
                            row.put("clearedUnits", Long.valueOf(rs.getLong("cleared_cnt")));
                            row.put("pendingUnits", Long.valueOf(rs.getLong("pending_cnt")));
                            row.put("duesFlaggedUnits", Long.valueOf(rs.getLong("flagged_cnt")));
                            items.add(row);
                        }
                    }
                }
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("tier", "E1");
                out.put("items", items);
                out.put("total", Integer.valueOf(items.size()));
                return out;
            }
        });
    }

    // =========================================================================
    // Internal Helpers
    // =========================================================================

    private void emitCloserUnavailableIfNeeded(Connection conn, Hrm07SecurityContext ctx, Hrm07ApprovalWorkflowService.CaseHeader c) throws SQLException {
        Map<String, Object> alert = new LinkedHashMap<String, Object>();
        alert.put("channel", "COMM-01");
        alert.put("alertType", "CLOSER_UNAVAILABLE");
        alert.put("exitCaseId", c.id.toString());
        alert.put("caseNumber", c.caseNumber);
        alert.put("actionRequired", "Principal (R05) must appoint a one-case delegate (R06/R31/R07)");
        core.insertOutbox(conn, ctx.getTenantId(), "EXIT_CASE", c.id, "CloserUnavailableAlert", alert);
        core.writeAudit(conn, ctx, "CLOSER_UNAVAILABLE", "EXIT_CASE", c.id, "WARN",
                "{\"caseNumber\":\"" + c.caseNumber + "\"}");
    }

    private boolean isOwnCaseViaRlsHelper(Connection conn, UUID tenantId, UUID caseId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT hrm.hrm07_is_own_case(?, ?)")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, caseId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    private String lookupCaseStatusSystem(final UUID tenantId, final UUID caseId) throws SQLException {
        return core.getDb().withSystemSchedulerTransaction(new Hrm07Database.SqlWork<String>() {
            @Override
            public String apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT status FROM hrm.exit_cases WHERE tenant_id = ? AND id = ?")) {
                    ps.setObject(1, tenantId);
                    ps.setObject(2, caseId);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getString(1) : null;
                    }
                }
            }
        });
    }

    private void regressReadyToClearanceSystem(final Hrm07SecurityContext ctx, final UUID caseId, final String reason) throws SQLException {
        core.getDb().withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
            @Override
            public Void apply(Connection conn) throws SQLException {
                try (PreparedStatement reg = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET status = 'CLEARANCE_IN_PROGRESS', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status = 'READY_FOR_CLOSURE'")) {
                    reg.setObject(1, ctx.getUserId());
                    reg.setObject(2, ctx.getTenantId());
                    reg.setObject(3, caseId);
                    if (reg.executeUpdate() > 0) {
                        core.writeStageHistory(conn, ctx, caseId, ExitStateMachine.READY_FOR_CLOSURE, ExitStateMachine.CLEARANCE_IN_PROGRESS,
                                "CLEARANCE_REOPENED", reason);
                    }
                }
                return null;
            }
        });
    }

    private void promoteReadyForClosureIfComplete(final Hrm07SecurityContext ctx, final UUID caseId) throws SQLException {
        core.getDb().withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
            @Override
            public Void apply(Connection conn) throws SQLException {
                if (countUnresolvedClearances(conn, ctx.getTenantId(), caseId) == 0) {
                    try (PreparedStatement upd = conn.prepareStatement(
                            "UPDATE hrm.exit_cases SET status = 'READY_FOR_CLOSURE', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                            "WHERE tenant_id = ? AND id = ? AND status = 'CLEARANCE_IN_PROGRESS'")) {
                        upd.setObject(1, ctx.getUserId());
                        upd.setObject(2, ctx.getTenantId());
                        upd.setObject(3, caseId);
                        if (upd.executeUpdate() > 0) {
                            core.writeStageHistory(conn, ctx, caseId, ExitStateMachine.CLEARANCE_IN_PROGRESS, ExitStateMachine.READY_FOR_CLOSURE,
                                    "ALL_CLEARANCES_RESOLVED", "All applicable No-Due clearances resolved");
                        }
                    }
                }
                return null;
            }
        });
    }

    private void tryPromoteToReadyForClosure(Connection conn, Hrm07SecurityContext ctx, Hrm07ApprovalWorkflowService.CaseHeader c) throws SQLException {
        if (!ExitStateMachine.CLEARANCE_IN_PROGRESS.equals(c.status)) return;
        if (countUnresolvedClearances(conn, ctx.getTenantId(), c.id) == 0) {
            try (PreparedStatement upd = conn.prepareStatement(
                    "UPDATE hrm.exit_cases SET status = 'READY_FOR_CLOSURE', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND id = ? AND status = 'CLEARANCE_IN_PROGRESS'")) {
                upd.setObject(1, ctx.getUserId());
                upd.setObject(2, ctx.getTenantId());
                upd.setObject(3, c.id);
                if (upd.executeUpdate() > 0) {
                    core.writeStageHistory(conn, ctx, c.id, ExitStateMachine.CLEARANCE_IN_PROGRESS, ExitStateMachine.READY_FOR_CLOSURE,
                            "ALL_CLEARANCES_RESOLVED", "All applicable No-Due clearances resolved");
                }
            }
        }
    }

    private long countUnresolvedClearances(Connection conn, UUID tenantId, UUID caseId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT count(*) FROM hrm.exit_clearances WHERE tenant_id = ? AND exit_case_id = ? AND status IN ('PENDING','DUES_FLAGGED')")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, caseId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    private Set<UUID> loadFallbackAttestorIds(Connection conn, UUID tenantId, UUID caseId) throws SQLException {
        Set<UUID> ids = new HashSet<UUID>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT DISTINCT fallback_attestor_id FROM hrm.exit_clearances " +
                "WHERE tenant_id = ? AND exit_case_id = ? AND fallback_attestor_id IS NOT NULL")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, caseId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    UUID u = (UUID) rs.getObject(1);
                    if (u != null) ids.add(u);
                }
            }
        }
        return ids;
    }

    private List<Map<String, Object>> loadApprovedRecoveries(Connection conn, UUID tenantId, UUID caseId) throws SQLException {
        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT unit_code, dues_amount, dues_description FROM hrm.exit_clearances " +
                "WHERE tenant_id = ? AND exit_case_id = ? AND status = 'CLEARED_WITH_RECOVERY'")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, caseId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> r = new LinkedHashMap<String, Object>();
                    r.put("unitCode", rs.getString("unit_code"));
                    r.put("amount", rs.getBigDecimal("dues_amount"));
                    r.put("description", rs.getString("dues_description"));
                    list.add(r);
                }
            }
        }
        return list;
    }

    private boolean isAuthorizedSignatoryForUnit(Hrm07SecurityContext ctx, ClearanceRow clr) {
        if (ctx.getCollegeId() == null || !ctx.getCollegeId().equals(clr.collegeId)) return false;
        if ("DEPT".equals(clr.scopeLevel) && (ctx.getDepartmentId() == null || !ctx.getDepartmentId().equals(clr.departmentId))) {
            return false;
        }
        String r = ctx.getRoleCode();
        if ("ACADEMIC_DEPT".equals(clr.unitCode)) return "HOD".equals(r);
        if ("LIBRARY".equals(clr.unitCode)) return "LIBRARIAN".equals(r);
        if ("HOSTEL".equals(clr.unitCode)) return "HOSTEL_WARDEN".equals(r);
        if ("FACILITIES".equals(clr.unitCode)) return "FACILITY_MANAGER".equals(r);
        if ("IT_ASSETS".equals(clr.unitCode)) return "IT_MANAGER".equals(r);
        if ("FINANCE".equals(clr.unitCode)) return "FINANCE_MANAGER".equals(r) || "ACCOUNTANT".equals(r);
        return r.equalsIgnoreCase(clr.owningRoleCode);
    }

    private static final class ClearanceRow {
        UUID id, exitCaseId, collegeId, departmentId, recoveryApprover1Id;
        String unitCode, owningRoleCode, scopeLevel, status;
    }

    private ClearanceRow loadClearanceRow(Connection conn, UUID tenantId, UUID itemId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, exit_case_id, unit_code, owning_role_code, scope_level, college_id, department_id, status, recovery_approver_1_id " +
                "FROM hrm.exit_clearances WHERE tenant_id = ? AND id = ? LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, itemId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ProblemJson.ApiException(404, "HRM07_CLEARANCE_NOT_FOUND", "Not Found", "Clearance item not found or out of scope.");
                }
                ClearanceRow r = new ClearanceRow();
                r.id = (UUID) rs.getObject("id");
                r.exitCaseId = (UUID) rs.getObject("exit_case_id");
                r.unitCode = rs.getString("unit_code");
                r.owningRoleCode = rs.getString("owning_role_code");
                r.scopeLevel = rs.getString("scope_level");
                r.collegeId = (UUID) rs.getObject("college_id");
                r.departmentId = (UUID) rs.getObject("department_id");
                r.status = rs.getString("status");
                r.recoveryApprover1Id = (UUID) rs.getObject("recovery_approver_1_id");
                return r;
            }
        }
    }

    private Map<String, Object> loadClearanceMap(Connection conn, Hrm07SecurityContext ctx, UUID itemId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM hrm.exit_clearances WHERE tenant_id = ? AND id = ? LIMIT 1")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, itemId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM07_CLEARANCE_NOT_FOUND", "Not Found", "Clearance item not found.");
                return mapClearanceRow(rs, ctx);
            }
        }
    }

    private Map<String, Object> mapClearanceRow(ResultSet rs, Hrm07SecurityContext ctx) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("id", rs.getObject("id").toString());
        m.put("exitCaseId", rs.getObject("exit_case_id").toString());
        m.put("unitCode", rs.getString("unit_code"));
        m.put("unitName", rs.getString("unit_name"));
        m.put("owningRoleCode", rs.getString("owning_role_code"));
        m.put("scopeLevel", rs.getString("scope_level"));
        m.put("collegeId", rs.getObject("college_id").toString());
        Object dept = rs.getObject("department_id");
        m.put("departmentId", dept == null ? null : dept.toString());
        m.put("status", rs.getString("status"));
        m.put("applicabilityTrace", rs.getString("applicability_trace"));
        m.put("reopenCount", Integer.valueOf(rs.getInt("reopen_count")));
        m.put("fallbackAttested", Boolean.valueOf(rs.getObject("fallback_attestor_id") != null));
        // E2 dues details masked from College Admin (R04)
        if (!ctx.isCollegeAdmin()) {
            m.put("duesAmount", rs.getBigDecimal("dues_amount"));
            m.put("duesDescription", rs.getString("dues_description"));
            m.put("paymentReceiptRef", rs.getString("payment_receipt_ref"));
            m.put("fallbackReason", rs.getString("fallback_reason"));
            m.put("recoveryApprover1Role", rs.getString("recovery_approver_1_role"));
            m.put("recoveryApprover2Role", rs.getString("recovery_approver_2_role"));
        }
        return m;
    }

    private String lookupCaseStatusByClearanceIdSystem(final UUID tenantId, final UUID clearanceId) {
        try {
            return core.getDb().withSystemSchedulerTransaction(new Hrm07Database.SqlWork<String>() {
                @Override
                public String apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT c.status FROM hrm.exit_clearances cl JOIN hrm.exit_cases c " +
                            "ON c.tenant_id = cl.tenant_id AND c.id = cl.exit_case_id " +
                            "WHERE cl.tenant_id = ? AND cl.id = ? LIMIT 1")) {
                        ps.setObject(1, tenantId);
                        ps.setObject(2, clearanceId);
                        try (ResultSet rs = ps.executeQuery()) {
                            return rs.next() ? rs.getString("status") : null;
                        }
                    }
                }
            });
        } catch (SQLException ex) {
            return null;
        }
    }

    private static String requireNonBlank(String val, String field) {
        if (val == null || val.trim().isEmpty()) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", field + " is required.");
        }
        return val.trim();
    }
}
