package com.campx.hrm.exit.service;

import com.campx.hrm.exit.domain.ExitStateMachine;
import com.campx.hrm.exit.domain.NoticeEngine;
import com.campx.hrm.exit.persistence.Hrm07Database;
import com.campx.hrm.exit.security.Hrm07SecurityContext;
import com.campx.hrm.exit.security.Hrm07SecurityMasker;
import com.campx.hrm.exit.util.JsonUtil;
import com.campx.hrm.exit.util.ProblemJson;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Gate G4 Approvals, LWD Modification, Withdrawals, Termination/Absconding Reversals,
 * HOD Review & SLA Escalation, and R05-Only Delegations (US-014..US-018, US-019 trigger).
 */
public class Hrm07ApprovalWorkflowService {

    private final Hrm07DomainService core;

    public Hrm07ApprovalWorkflowService(Hrm07DomainService core) {
        this.core = core;
    }

    // =========================================================================
    // US-018 — R05-Only Time-Bound & ONE_CASE Delegations (R06 / R31 / R07)
    // =========================================================================

    public Map<String, Object> createDelegation(final Hrm07SecurityContext ctx, final Map<String, Object> body) {
        if (!ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM07_DELEGATION_R05_ONLY", "Forbidden",
                    "Only Principal (R05) holding hrm07.delegation.manage may configure exit delegations.");
        }
        final UUID delegateUserId = parseRequiredUuid(JsonUtil.str(body, "delegateUserId"), "delegateUserId");
        if (delegateUserId.equals(ctx.getUserId())) {
            throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden", "Principal cannot delegate to self.");
        }
        final String delegateRole = Hrm07SecurityContext.normalizeRole(JsonUtil.str(body, "delegateRole"));
        if (!Hrm07SecurityContext.DELEGATE_ELIGIBLE_ROLES.contains(delegateRole)) {
            throw new ProblemJson.ApiException(422, "HRM07_INVALID_DELEGATE_ROLE", "Unprocessable Entity",
                    "Principal may delegate ONLY to Vice Principal (R06), Registrar (R31), or Dean (R07) — never R17/R18/R04/R08.");
        }
        final String delegationType = JsonUtil.strOr(body, "delegationType", "TIME_BOUND").toUpperCase(Locale.ROOT);
        if (!"TIME_BOUND".equals(delegationType) && !"ONE_CASE".equals(delegationType)) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request",
                    "delegationType must be TIME_BOUND or ONE_CASE.");
        }
        final UUID caseId = parseOptionalUuid(JsonUtil.str(body, "caseId"));
        if ("ONE_CASE".equals(delegationType) && caseId == null) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request",
                    "caseId is required for ONE_CASE delegation.");
        }
        if ("TIME_BOUND".equals(delegationType) && caseId != null) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request",
                    "caseId must be omitted for TIME_BOUND delegation.");
        }
        final String reason = requireNonBlank(JsonUtil.str(body, "reason"), "reason");
        final Instant startsAt = parseInstantOr(JsonUtil.str(body, "startsAt"), Instant.now().minusSeconds(60));
        final Instant endsAt = parseInstantOr(JsonUtil.str(body, "endsAt"), Instant.now().plusSeconds(86400L * 7));
        if (endsAt.isBefore(startsAt)) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", "endsAt must be >= startsAt.");
        }

        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                UUID id = UUID.randomUUID();
                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO hrm.exit_approval_delegations (id, tenant_id, delegator_user_id, delegator_role, " +
                        "delegate_user_id, delegate_role, delegation_type, case_id, reason, starts_at, ends_at, status, created_by) " +
                        "VALUES (?, ?, ?, 'PRINCIPAL', ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?)")) {
                    ins.setObject(1, id);
                    ins.setObject(2, ctx.getTenantId());
                    ins.setObject(3, ctx.getUserId());
                    ins.setObject(4, delegateUserId);
                    ins.setString(5, delegateRole);
                    ins.setString(6, delegationType);
                    ins.setObject(7, caseId);
                    ins.setString(8, reason);
                    ins.setTimestamp(9, Timestamp.from(startsAt));
                    ins.setTimestamp(10, Timestamp.from(endsAt));
                    ins.setObject(11, ctx.getUserId());
                    ins.executeUpdate();
                }
                core.writeAudit(conn, ctx, "HRM07_DELEGATION_CREATED", "EXIT_DELEGATION", id, "SUCCESS",
                        "{\"delegateRole\":\"" + delegateRole + "\",\"delegationType\":\"" + delegationType + "\"}");
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", id.toString());
                out.put("delegateUserId", delegateUserId.toString());
                out.put("delegateRole", delegateRole);
                out.put("delegationType", delegationType);
                out.put("caseId", caseId == null ? null : caseId.toString());
                out.put("startsAt", startsAt.toString());
                out.put("endsAt", endsAt.toString());
                out.put("status", "ACTIVE");
                return out;
            }
        });
    }

    public Map<String, Object> listDelegations(final Hrm07SecurityContext ctx) {
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, delegator_user_id, delegate_user_id, delegate_role, delegation_type, case_id, reason, starts_at, ends_at, status " +
                        "FROM hrm.exit_approval_delegations WHERE tenant_id = ? ORDER BY created_at DESC LIMIT 100")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> r = new LinkedHashMap<String, Object>();
                            r.put("id", rs.getObject("id").toString());
                            r.put("delegatorUserId", rs.getObject("delegator_user_id").toString());
                            r.put("delegateUserId", rs.getObject("delegate_user_id").toString());
                            r.put("delegateRole", rs.getString("delegate_role"));
                            r.put("delegationType", rs.getString("delegation_type"));
                            Object cid = rs.getObject("case_id");
                            r.put("caseId", cid == null ? null : cid.toString());
                            r.put("reason", rs.getString("reason"));
                            r.put("startsAt", rs.getTimestamp("starts_at").toInstant().toString());
                            r.put("endsAt", rs.getTimestamp("ends_at").toInstant().toString());
                            r.put("status", rs.getString("status"));
                            items.add(r);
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

    public Map<String, Object> revokeDelegation(final Hrm07SecurityContext ctx, final UUID delegationId) {
        if (!ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM07_DELEGATION_R05_ONLY", "Forbidden",
                    "Only Principal (R05) may revoke exit delegations.");
        }
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_approval_delegations SET status = 'REVOKED', revoked_at = now(), revoked_by = ?, " +
                        "updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status = 'ACTIVE'")) {
                    upd.setObject(1, ctx.getUserId());
                    upd.setObject(2, ctx.getUserId());
                    upd.setObject(3, ctx.getTenantId());
                    upd.setObject(4, delegationId);
                    if (upd.executeUpdate() == 0) {
                        throw new ProblemJson.ApiException(404, "HRM07_DELEGATION_NOT_FOUND", "Not Found", "Active delegation not found.");
                    }
                }
                core.writeAudit(conn, ctx, "HRM07_DELEGATION_REVOKED", "EXIT_DELEGATION", delegationId, "SUCCESS", "{}");
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", delegationId.toString());
                out.put("status", "REVOKED");
                return out;
            }
        });
    }

    // =========================================================================
    // US-015 — HOD Dept Review & Absent/Vacant/Overdue HOD Escalation
    // =========================================================================

    public Map<String, Object> hodReview(final Hrm07SecurityContext ctx, final UUID caseId, final Map<String, Object> body) {
        if (!ctx.isHod()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only Head of Department (HOD, R08) holding hrm07.case.review may submit HOD review.");
        }
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                CaseHeader c = loadCaseHeader(conn, ctx.getTenantId(), caseId);
                if (isSelf(ctx, c)) {
                    core.writeAudit(conn, ctx, "HRM07_SOD_REFUSED", "EXIT_CASE", caseId, "DENIED", "{\"rule\":\"HOD_SELF_REVIEW\"}");
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                            "SoD violation: HOD cannot review their own resignation.");
                }
                if (ctx.getCollegeId() == null || ctx.getDepartmentId() == null
                        || !ctx.getCollegeId().equals(c.collegeId) || !ctx.getDepartmentId().equals(c.departmentId)) {
                    throw new ProblemJson.ApiException(403, "HRM07_DEPT_SCOPE_DENIED", "Forbidden",
                            "HOD review is restricted to own campus and department.");
                }
                ExitStateMachine.requireTransition(c.status, ExitStateMachine.HOD_REVIEWED);

                LocalDate recLwd = parseOptionalDate(JsonUtil.str(body, "recommendedLwd"));
                String comments = JsonUtil.strOr(body, "comments", "Department review completed");

                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET status = 'HOD_REVIEWED', hod_reviewed_by = ?, hod_reviewed_at = now(), " +
                        "proposed_lwd = COALESCE(?, proposed_lwd), updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'")) {
                    upd.setObject(1, ctx.getUserId());
                    upd.setDate(2, recLwd == null ? null : Date.valueOf(recLwd));
                    upd.setObject(3, ctx.getUserId());
                    upd.setObject(4, ctx.getTenantId());
                    upd.setObject(5, caseId);
                    if (upd.executeUpdate() == 0) {
                        throw new ProblemJson.ApiException(409, "HRM07_VERSION_CONFLICT", "Conflict", "Case is no longer in SUBMITTED.");
                    }
                }
                insertApprovalRow(conn, ctx, caseId, "HOD_REVIEW", "RECOMMENDED", null, c.proposedLwd, recLwd, null, null, comments, null, null, null);
                core.writeStageHistory(conn, ctx, caseId, c.status, ExitStateMachine.HOD_REVIEWED, "HOD_REVIEWED", comments);
                core.writeAudit(conn, ctx, "HRM07_HOD_REVIEWED", "EXIT_CASE", caseId, "SUCCESS", "{}");
                return core.loadCaseById(conn, ctx, caseId);
            }
        });
    }

    public Map<String, Object> escalateAbsentHod(final Hrm07SecurityContext ctx, final UUID caseId, final Map<String, Object> body) {
        if (!ctx.isHrManager() && !ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) or Principal (R05) may escalate an absent/vacant HOD case.");
        }
        final String reason = requireNonBlank(JsonUtil.str(body, "reason"), "reason");
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                CaseHeader c = loadCaseHeader(conn, ctx.getTenantId(), caseId);
                ExitStateMachine.requireTransition(c.status, ExitStateMachine.PENDING_PRINCIPAL_APPROVAL);
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET status = 'PENDING_PRINCIPAL_APPROVAL', hod_escalated_at = now(), " +
                        "hod_escalation_reason = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'")) {
                    upd.setString(1, reason);
                    upd.setObject(2, ctx.getUserId());
                    upd.setObject(3, ctx.getTenantId());
                    upd.setObject(4, caseId);
                    if (upd.executeUpdate() == 0) {
                        throw new ProblemJson.ApiException(409, "HRM07_VERSION_CONFLICT", "Conflict", "Case is no longer in SUBMITTED.");
                    }
                }
                insertApprovalRow(conn, ctx, caseId, "HOD_REVIEW", "ESCALATED", null, null, null, null, null, reason, null, null, null);
                core.writeStageHistory(conn, ctx, caseId, c.status, ExitStateMachine.PENDING_PRINCIPAL_APPROVAL, "HOD_ESCALATED", reason);
                core.writeAudit(conn, ctx, "HRM07_HOD_ESCALATED", "EXIT_CASE", caseId, "SUCCESS", "{\"reason\":\"HOD_ABSENT_OR_VACANT\"}");
                return core.loadCaseById(conn, ctx, caseId);
            }
        });
    }

    // =========================================================================
    // US-016 & US-018 & US-019 — Separation Approval, Board Record & Clearances
    // =========================================================================

    public Map<String, Object> approveOrRejectCase(final Hrm07SecurityContext ctx, final UUID caseId,
                                                   final Map<String, Object> body, final Integer expectedRowVersion) {
        return approveOrRejectCase(ctx, caseId, body, expectedRowVersion, null);
    }

    public Map<String, Object> approveOrRejectCase(final Hrm07SecurityContext ctx, final UUID caseId,
                                                   final Map<String, Object> body, final Integer expectedRowVersion,
                                                   final String idempotencyKey) {
        final String decision = JsonUtil.strOr(body, "decision", "APPROVED").toUpperCase(Locale.ROOT);
        if (!"APPROVED".equals(decision) && !"MODIFIED_LWD".equals(decision) && !"REJECTED".equals(decision)) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request",
                    "decision must be APPROVED, MODIFIED_LWD, or REJECTED.");
        }

        final String[] approvedLwdHolder = new String[1];
        final UUID[] empHolder = new UUID[1];
        final boolean[] isReplay = new boolean[1];
        Map<String, Object> result = core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                CaseHeader c = loadCaseHeader(conn, ctx.getTenantId(), caseId);
                // US-016 Idempotency-Key replay guard
                if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                    try (PreparedStatement chk = conn.prepareStatement(
                            "SELECT 1 FROM hrm.exit_stage_history WHERE tenant_id = ? AND exit_case_id = ? AND reason_redacted LIKE ? LIMIT 1")) {
                        chk.setObject(1, ctx.getTenantId());
                        chk.setObject(2, caseId);
                        chk.setString(3, "%[idem:" + idempotencyKey.trim() + "]%");
                        try (ResultSet rs = chk.executeQuery()) {
                            if (rs.next()) {
                                isReplay[0] = true;
                                Map<String, Object> replay = core.loadCaseById(conn, ctx, caseId);
                                replay.put("idempotentReplay", Boolean.TRUE);
                                return replay;
                            }
                        }
                    }
                }
                if (expectedRowVersion != null && c.rowVersion != expectedRowVersion.intValue()) {
                    throw new ProblemJson.ApiException(409, "HRM07_VERSION_CONFLICT", "Conflict",
                            "Stale rowVersion; reload exit case and retry.");
                }
                if (isSelf(ctx, c)) {
                    core.writeAudit(conn, ctx, "HRM07_SOD_REFUSED", "EXIT_CASE", caseId, "DENIED", "{\"rule\":\"SELF_APPROVAL\"}");
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                            "SoD violation: actor cannot approve or reject their own separation.");
                }

                // Determine active delegation for R06/R07/R31
                UUID delegationId = null;
                boolean isValidDelegate = false;
                if (ctx.isDelegateEligibleRole()) {
                    delegationId = findActiveDelegationId(conn, ctx.getTenantId(), ctx.getUserId(), caseId);
                    isValidDelegate = (delegationId != null);
                }

                boolean isExternalBoardRecord = JsonUtil.str(body, "externalApprovalRef") != null
                        && !JsonUtil.str(body, "externalApprovalRef").isEmpty();

                // Top-of-chain & multi-approver governance (OD-12)
                if (ExitStateMachine.isR05OrDelegateOnlyType(c.separationType)) {
                    if (!ctx.isPrincipal() && !isValidDelegate) {
                        core.writeAudit(conn, ctx, "HRM07_SOD_REFUSED", "EXIT_CASE", caseId, "DENIED",
                                "{\"rule\":\"R05_OR_DELEGATE_ONLY_FOR_" + c.separationType + "\"}");
                        throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                                c.separationType + " may ONLY be approved by Principal (R05) or a valid R05 delegate (never R17).");
                    }
                } else if ("DEATH_IN_SERVICE".equals(c.separationType)) {
                    Map<String, Object> pol = core.loadActivePolicy(conn, ctx.getTenantId());
                    boolean allowR17 = pol == null || Boolean.TRUE.equals(pol.get("allowR17DeathInServiceConfirm"));
                    if (!ctx.isPrincipal() && !isValidDelegate && !(allowR17 && ctx.isHrManager())) {
                        throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                                "Not authorized to confirm DEATH_IN_SERVICE.");
                    }
                } else if (isExternalBoardRecord) {
                    // R05 own separation via external Trust/Board resolution recorded by non-requester R17
                    if (!ctx.isHrManager()) {
                        throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                                "Only non-requester HR Manager (R17) may record an external Board resolution.");
                    }
                    if (parseOptionalDate(JsonUtil.str(body, "externalResolutionDate")) == null
                            || parseOptionalUuid(JsonUtil.str(body, "externalDocRef")) == null) {
                        throw new ProblemJson.ApiException(422, "HRM07_BOARD_PROVENANCE_REQUIRED", "Unprocessable Entity",
                                "External Board approval requires externalApprovalRef, externalResolutionDate, and verified STM-06 externalDocRef.");
                    }
                } else {
                    if (!ctx.isPrincipal() && !isValidDelegate && !ctx.isHrManager()) {
                        throw new ProblemJson.ApiException(403, "HRM07_DELEGATION_REQUIRED", "Forbidden",
                                "Only Principal (R05), an active R05 delegate, or HR Manager (R17) may approve this separation.");
                    }
                }

                String reason = JsonUtil.str(body, "reason");
                if ("REJECTED".equals(decision)) {
                    if (reason == null || reason.isEmpty()) {
                        throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request",
                                "Mandatory rejection reason is required.");
                    }
                    ExitStateMachine.requireTransition(c.status, ExitStateMachine.REJECTED);
                    try (PreparedStatement upd = conn.prepareStatement(
                            "UPDATE hrm.exit_cases SET status = 'REJECTED', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                            "WHERE tenant_id = ? AND id = ? AND row_version = ?")) {
                        upd.setObject(1, ctx.getUserId());
                        upd.setObject(2, ctx.getTenantId());
                        upd.setObject(3, caseId);
                        upd.setInt(4, c.rowVersion);
                        if (upd.executeUpdate() == 0) {
                            throw new ProblemJson.ApiException(409, "HRM07_VERSION_CONFLICT", "Conflict", "Concurrent modification.");
                        }
                    }
                    insertApprovalRow(conn, ctx, caseId, "SEPARATION_APPROVAL", "REJECTED", delegationId, c.proposedLwd, null, null, null, reason, null, null, null);
                    core.writeStageHistory(conn, ctx, caseId, c.status, ExitStateMachine.REJECTED, "SEPARATION_REJECTED", reason);
                    core.writeAudit(conn, ctx, "HRM07_CASE_REJECTED", "EXIT_CASE", caseId, "SUCCESS", "{}");
                    return core.loadCaseById(conn, ctx, caseId);
                }

                // APPROVED or MODIFIED_LWD
                ExitStateMachine.requireTransition(c.status, ExitStateMachine.APPROVED_ON_NOTICE);
                Map<String, Object> policy = core.loadActivePolicy(conn, ctx.getTenantId());
                int revHourIst = policy != null && policy.get("revocationHourIst") instanceof Number
                        ? ((Number) policy.get("revocationHourIst")).intValue() : 18;
                String clockMode = policy != null ? String.valueOf(policy.get("noticeClockStartMode")) : "DAY_AFTER_SUBMISSION";
                boolean leaveExtends = policy != null && Boolean.TRUE.equals(policy.get("leaveExtendsLwd"));

                LocalDate todayIst = NoticeEngine.todayIst();
                LocalDate approvedLwd = parseOptionalDate(JsonUtil.str(body, "approvedLwd"));
                if (approvedLwd == null) approvedLwd = c.proposedLwd != null ? c.proposedLwd : todayIst;
                int waivedDays = body.containsKey("waivedDays") && JsonUtil.integer(body, "waivedDays") != null
                        ? Math.max(0, JsonUtil.integer(body, "waivedDays").intValue()) : 0;

                NoticeEngine.NoticeComputation comp = NoticeEngine.compute(
                        c.separationType, c.policyNoticeDays, clockMode,
                        c.submittedDateIst != null ? c.submittedDateIst : todayIst,
                        todayIst, approvedLwd, leaveExtends, 0, waivedDays);

                Instant revocationDueAt = ExitStateMachine.isImmediateRevocationType(c.separationType)
                        ? Instant.now()
                        : NoticeEngine.revocationDueAtIst(comp.effectiveLwd, revHourIst).toInstant();

                // For external Board-recorded R05 own exits, store R17 in external_approval_recorded_by
                // and leave approved_by = NULL so R17 is not deadlocked from closing R05's exit!
                UUID approvedByCol = isExternalBoardRecord ? null : ctx.getUserId();
                String approvedByRoleCol = isExternalBoardRecord ? "EXTERNAL_BOARD" : ctx.getRoleCode();
                UUID extRecordedBy = isExternalBoardRecord ? ctx.getUserId() : null;
                String extRef = isExternalBoardRecord ? JsonUtil.str(body, "externalApprovalRef") : null;
                LocalDate extDate = isExternalBoardRecord ? parseOptionalDate(JsonUtil.str(body, "externalResolutionDate")) : null;
                UUID extDoc = isExternalBoardRecord ? parseOptionalUuid(JsonUtil.str(body, "externalDocRef")) : null;

                // Transition APPROVED_ON_NOTICE -> generate clearances -> CLEARANCE_IN_PROGRESS (US-019)
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET status = 'CLEARANCE_IN_PROGRESS', approved_lwd = ?, standard_lwd = ?, " +
                        "waived_days = ?, buyout_recovery_days = ?, approved_by = ?, approved_by_role = ?, approved_at = now(), " +
                        "external_board_ref = ?, external_board_resolution_date = ?, external_board_doc_ref = ?, external_approval_recorded_by = ?, " +
                        "revocation_due_at = ?, revocation_emitted_at = CASE WHEN ? THEN now() ELSE revocation_emitted_at END, " +
                        "updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND row_version = ?")) {
                    upd.setDate(1, Date.valueOf(comp.effectiveLwd));
                    upd.setDate(2, Date.valueOf(comp.standardLwd));
                    upd.setInt(3, comp.waivedDays);
                    upd.setInt(4, comp.buyoutRecoveryDays);
                    upd.setObject(5, approvedByCol);
                    upd.setString(6, approvedByRoleCol);
                    upd.setString(7, extRef);
                    upd.setDate(8, extDate == null ? null : Date.valueOf(extDate));
                    upd.setObject(9, extDoc);
                    upd.setObject(10, extRecordedBy);
                    upd.setTimestamp(11, Timestamp.from(revocationDueAt));
                    upd.setBoolean(12, ExitStateMachine.isImmediateRevocationType(c.separationType));
                    upd.setObject(13, ctx.getUserId());
                    upd.setObject(14, ctx.getTenantId());
                    upd.setObject(15, caseId);
                    upd.setInt(16, c.rowVersion);
                    if (upd.executeUpdate() == 0) {
                        throw new ProblemJson.ApiException(409, "HRM07_VERSION_CONFLICT", "Conflict", "Concurrent modification.");
                    }
                }

                String stage = isExternalBoardRecord ? "EXTERNAL_BOARD_RECORD"
                        : ("DEATH_IN_SERVICE".equals(c.separationType) ? "DEATH_CONFIRMATION" : "SEPARATION_APPROVAL");
                insertApprovalRow(conn, ctx, caseId, stage, decision, delegationId, c.proposedLwd, comp.effectiveLwd,
                        Integer.valueOf(comp.waivedDays), Integer.valueOf(comp.buyoutRecoveryDays), reason, extRef, extDate, extDoc);

                core.writeStageHistory(conn, ctx, caseId, c.status, ExitStateMachine.APPROVED_ON_NOTICE,
                        "SEPARATION_" + decision, reason != null ? reason : "Separation approved");

                // US-019: Generate applicability-aware No-Due clearance rows from hrm.exit_clearance_units
                boolean isHostelResident = Boolean.TRUE.equals(JsonUtil.bool(body, "isHostelResident"));
                generateClearancesForCase(conn, ctx, c, isHostelResident);

                // US-023: Auto-waive handover for TERMINATION, ABSCONDING, DEATH_IN_SERVICE
                if (ExitStateMachine.isImmediateRevocationType(c.separationType)) {
                    try (PreparedStatement ho = conn.prepareStatement(
                            "INSERT INTO hrm.exit_handovers (tenant_id, exit_case_id, college_id, department_id, handover_type, title, status, created_by) " +
                            "VALUES (?, ?, ?, ?, 'ADMINISTRATIVE_KT', 'Auto-waived per separation policy', 'WAIVED', ?)")) {
                        ho.setObject(1, ctx.getTenantId());
                        ho.setObject(2, caseId);
                        ho.setObject(3, c.collegeId);
                        ho.setObject(4, c.departmentId);
                        ho.setObject(5, ctx.getUserId());
                        ho.executeUpdate();
                    }
                }

                // US-016: Persist provisional HRM-05 settlement notice (ZERO gratuity math)
                try (PreparedStatement fnf = conn.prepareStatement(
                        "INSERT INTO hrm.exit_settlement_inputs (tenant_id, exit_case_id, employee_id, join_date, approved_lwd, " +
                        "waived_days, buyout_recovery_days, provisional_status, provisional_sent_at, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, 'SENT', now(), ?) " +
                        "ON CONFLICT (tenant_id, exit_case_id) DO UPDATE SET " +
                        "approved_lwd = EXCLUDED.approved_lwd, waived_days = EXCLUDED.waived_days, buyout_recovery_days = EXCLUDED.buyout_recovery_days, " +
                        "provisional_status = 'UPDATED', provisional_sent_at = now(), updated_at = now(), row_version = hrm.exit_settlement_inputs.row_version + 1")) {
                    fnf.setObject(1, ctx.getTenantId());
                    fnf.setObject(2, caseId);
                    fnf.setObject(3, c.employeeId);
                    fnf.setDate(4, c.dateOfJoining == null ? null : Date.valueOf(c.dateOfJoining));
                    fnf.setDate(5, Date.valueOf(comp.effectiveLwd));
                    fnf.setInt(6, comp.waivedDays);
                    fnf.setInt(7, comp.buyoutRecoveryDays);
                    fnf.setObject(8, ctx.getUserId());
                    fnf.executeUpdate();
                }

                // Emit EmployeeOffboardingWorkReassignmentDue to CADM-02 (OD-18)
                Map<String, Object> workReassign = new LinkedHashMap<String, Object>();
                workReassign.put("eventType", "EmployeeOffboardingWorkReassignmentDue");
                workReassign.put("source", "HRM-07");
                workReassign.put("targetService", "CADM-02");
                workReassign.put("tenantId", ctx.getTenantId().toString());
                workReassign.put("campusId", c.collegeId.toString());
                workReassign.put("employeeRef", c.employeeId.toString());
                workReassign.put("exitCaseId", caseId.toString());
                workReassign.put("approvedLwd", comp.effectiveLwd.toString());
                core.insertOutbox(conn, ctx.getTenantId(), "EXIT_CASE", caseId, "EmployeeOffboardingWorkReassignmentDue", workReassign);

                // Immediate IAM access revocation on TERMINATION, ABSCONDING, DEATH_IN_SERVICE (OD-07)
                if (ExitStateMachine.isImmediateRevocationType(c.separationType)) {
                    Map<String, Object> rev = new LinkedHashMap<String, Object>();
                    rev.put("eventType", "EmployeeAccessRevocationDue");
                    rev.put("source", "HRM-07");
                    rev.put("immediate", Boolean.TRUE);
                    rev.put("tenantId", ctx.getTenantId().toString());
                    rev.put("campusId", c.collegeId.toString());
                    rev.put("employeeRef", c.employeeId.toString());
                    rev.put("exitCaseId", caseId.toString());
                    rev.put("separationType", c.separationType);
                    core.insertOutbox(conn, ctx.getTenantId(), "EXIT_CASE", caseId, "EmployeeAccessRevocationDue", rev);
                }

                core.writeStageHistory(conn, ctx, caseId, ExitStateMachine.APPROVED_ON_NOTICE, ExitStateMachine.CLEARANCE_IN_PROGRESS,
                        "CLEARANCES_GENERATED", "Applicable No-Due clearances generated"
                                + (idempotencyKey != null && !idempotencyKey.trim().isEmpty() ? " [idem:" + idempotencyKey.trim() + "]" : ""));
                core.writeAudit(conn, ctx, "HRM07_CASE_APPROVED", "EXIT_CASE", caseId, "SUCCESS",
                        "{\"decision\":\"" + decision + "\",\"approvedLwd\":\"" + comp.effectiveLwd + "\"}");
                approvedLwdHolder[0] = comp.effectiveLwd.toString();
                empHolder[0] = c.employeeId;
                return core.loadCaseById(conn, ctx, caseId);
            }
        });

        if (!isReplay[0] && empHolder[0] != null && approvedLwdHolder[0] != null) {
            core.getDownstreamClient().notifyHrm01StatusHandoff(ctx, empHolder[0], caseId, "NOTICE_PERIOD",
                    null, approvedLwdHolder[0], "hrm07-approve-h1-" + caseId);
            core.getDownstreamClient().notifyHrm05ProvisionalExit(ctx, empHolder[0], caseId, "SET_PROVISIONAL_HOLD",
                    approvedLwdHolder[0], "Separation approved", "hrm07-approve-h5-" + caseId);
        }
        return result;
    }

    // =========================================================================
    // US-017 — Post-Approval LWD Modification (PATCH /cases/{id}/lwd)
    // =========================================================================

    public Map<String, Object> modifyApprovedLwd(final Hrm07SecurityContext ctx, final UUID caseId,
                                                 final Map<String, Object> body, final Integer expectedRowVersion) {
        final LocalDate newLwd = parseOptionalDate(JsonUtil.str(body, "approvedLwd"));
        if (newLwd == null) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", "approvedLwd is required.");
        }
        final String reason = requireNonBlank(JsonUtil.str(body, "reason"), "reason");

        final UUID[] empHolder = new UUID[1];
        final String[] lwdHolder = new String[1];
        Map<String, Object> res = core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                CaseHeader c = loadCaseHeader(conn, ctx.getTenantId(), caseId);
                if (expectedRowVersion != null && c.rowVersion != expectedRowVersion.intValue()) {
                    throw new ProblemJson.ApiException(409, "HRM07_VERSION_CONFLICT", "Conflict", "Stale rowVersion.");
                }
                if (isSelf(ctx, c)) {
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden", "Cannot modify own LWD.");
                }
                UUID delId = ctx.isDelegateEligibleRole() ? findActiveDelegationId(conn, ctx.getTenantId(), ctx.getUserId(), caseId) : null;
                if (!ctx.isPrincipal() && !ctx.isHrManager() && delId == null) {
                    throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                            "Only R05, valid R05 delegate, or R17 may modify approved LWD.");
                }
                if (!"APPROVED_ON_NOTICE".equals(c.status) && !"CLEARANCE_IN_PROGRESS".equals(c.status) && !"READY_FOR_CLOSURE".equals(c.status)) {
                    throw new ProblemJson.ApiException(422, "HRM07_INVALID_STATE", "Unprocessable Entity",
                            "LWD can only be modified while case is active post-approval and pre-closure.");
                }

                Map<String, Object> policy = core.loadActivePolicy(conn, ctx.getTenantId());
                int revHourIst = policy != null && policy.get("revocationHourIst") instanceof Number
                        ? ((Number) policy.get("revocationHourIst")).intValue() : 18;
                String clockMode = policy != null ? String.valueOf(policy.get("noticeClockStartMode")) : "DAY_AFTER_SUBMISSION";
                boolean leaveExtends = policy != null && Boolean.TRUE.equals(policy.get("leaveExtendsLwd"));
                int waivedDays = body.containsKey("waivedDays") && JsonUtil.integer(body, "waivedDays") != null
                        ? Math.max(0, JsonUtil.integer(body, "waivedDays").intValue()) : c.waivedDays;

                NoticeEngine.NoticeComputation comp = NoticeEngine.compute(
                        c.separationType, c.policyNoticeDays, clockMode, c.submittedDateIst,
                        NoticeEngine.todayIst(), newLwd, leaveExtends, 0, waivedDays);
                Instant newRevDue = NoticeEngine.revocationDueAtIst(comp.effectiveLwd, revHourIst).toInstant();

                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET approved_lwd = ?, waived_days = ?, buyout_recovery_days = ?, " +
                        "revocation_due_at = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND row_version = ?")) {
                    upd.setDate(1, Date.valueOf(comp.effectiveLwd));
                    upd.setInt(2, comp.waivedDays);
                    upd.setInt(3, comp.buyoutRecoveryDays);
                    upd.setTimestamp(4, Timestamp.from(newRevDue));
                    upd.setObject(5, ctx.getUserId());
                    upd.setObject(6, ctx.getTenantId());
                    upd.setObject(7, caseId);
                    upd.setInt(8, c.rowVersion);
                    if (upd.executeUpdate() == 0) {
                        throw new ProblemJson.ApiException(409, "HRM07_VERSION_CONFLICT", "Conflict", "Concurrent modification.");
                    }
                }
                try (PreparedStatement fnf = conn.prepareStatement(
                        "UPDATE hrm.exit_settlement_inputs SET approved_lwd = ?, waived_days = ?, buyout_recovery_days = ?, " +
                        "provisional_status = 'UPDATED', updated_at = now(), row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND exit_case_id = ?")) {
                    fnf.setDate(1, Date.valueOf(comp.effectiveLwd));
                    fnf.setInt(2, comp.waivedDays);
                    fnf.setInt(3, comp.buyoutRecoveryDays);
                    fnf.setObject(4, ctx.getTenantId());
                    fnf.setObject(5, caseId);
                    fnf.executeUpdate();
                }

                insertApprovalRow(conn, ctx, caseId, "LWD_MODIFICATION", "MODIFIED_LWD", delId, c.approvedLwd, comp.effectiveLwd,
                        Integer.valueOf(comp.waivedDays), Integer.valueOf(comp.buyoutRecoveryDays), reason, null, null, null);

                Map<String, Object> resched = new LinkedHashMap<String, Object>();
                resched.put("eventType", "EmployeeAccessRevocationRescheduled");
                resched.put("source", "HRM-07");
                resched.put("exitCaseId", caseId.toString());
                resched.put("employeeRef", c.employeeId.toString());
                resched.put("newApprovedLwd", comp.effectiveLwd.toString());
                resched.put("newRevocationDueAt", newRevDue.toString());
                core.insertOutbox(conn, ctx.getTenantId(), "EXIT_CASE", caseId, "EmployeeAccessRevocationRescheduled", resched);

                core.writeAudit(conn, ctx, "HRM07_LWD_MODIFIED", "EXIT_CASE", caseId, "SUCCESS",
                        "{\"previousLwd\":\"" + c.approvedLwd + "\",\"newLwd\":\"" + comp.effectiveLwd + "\"}");
                empHolder[0] = c.employeeId;
                lwdHolder[0] = comp.effectiveLwd.toString();
                return core.loadCaseById(conn, ctx, caseId);
            }
        });
        if (empHolder[0] != null && lwdHolder[0] != null) {
            core.getDownstreamClient().notifyHrm01StatusHandoff(ctx, empHolder[0], caseId, "NOTICE_PERIOD",
                    null, lwdHolder[0], "hrm07-lwd-h1-" + caseId + "-" + lwdHolder[0]);
            core.getDownstreamClient().notifyHrm05ProvisionalExit(ctx, empHolder[0], caseId, "UPDATE_PROVISIONAL_LWD",
                    lwdHolder[0], reason, "hrm07-lwd-h5-" + caseId + "-" + lwdHolder[0]);
        }
        return res;
    }

    // =========================================================================
    // US-014 — Withdrawal Request, Withdrawal Decision & Termination Reversal
    // =========================================================================

    public Map<String, Object> requestWithdrawal(final Hrm07SecurityContext ctx, final UUID caseId, final Map<String, Object> body) {
        final String reason = requireNonBlank(JsonUtil.str(body, "reason"), "reason");
        return core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                CaseHeader c = loadCaseHeader(conn, ctx.getTenantId(), caseId);
                if ("CLOSED_SEPARATED".equals(c.status)) {
                    throw new ProblemJson.ApiException(409, "HRM07_ALREADY_CLOSED", "Conflict",
                            "Cannot withdraw a case after CLOSED_SEPARATED.");
                }
                if (!isSelf(ctx, c) && !ctx.isHrOfficer()) {
                    throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                            "Only the separating employee or HR Officer (R18) may submit a withdrawal request.");
                }
                ExitStateMachine.requireTransition(c.status, ExitStateMachine.WITHDRAWAL_REQUESTED);

                Map<String, Object> policy = core.loadActivePolicy(conn, ctx.getTenantId());
                int cutoffDays = policy != null && policy.get("withdrawalCutoffDays") instanceof Number
                        ? ((Number) policy.get("withdrawalCutoffDays")).intValue() : 3;
                if (!NoticeEngine.isWithinWithdrawalCutoff(NoticeEngine.todayIst(), c.approvedLwd, cutoffDays)) {
                    throw new ProblemJson.ApiException(422, "HRM07_WITHDRAWAL_PAST_CUTOFF", "Unprocessable Entity",
                            "Withdrawal request is past the configured cutoff of " + cutoffDays + " days before approved LWD.");
                }

                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET prior_active_state = status, status = 'WITHDRAWAL_REQUESTED', " +
                        "updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status IN ('APPROVED_ON_NOTICE','CLEARANCE_IN_PROGRESS')")) {
                    upd.setObject(1, ctx.getUserId());
                    upd.setObject(2, ctx.getTenantId());
                    upd.setObject(3, caseId);
                    if (upd.executeUpdate() == 0) {
                        throw new ProblemJson.ApiException(409, "HRM07_VERSION_CONFLICT", "Conflict", "Case state changed.");
                    }
                }
                core.writeStageHistory(conn, ctx, caseId, c.status, ExitStateMachine.WITHDRAWAL_REQUESTED, "WITHDRAWAL_REQUESTED", reason);
                core.writeAudit(conn, ctx, "HRM07_WITHDRAWAL_REQUESTED", "EXIT_CASE", caseId, "SUCCESS",
                        "{\"priorActiveState\":\"" + c.status + "\"}");
                return core.loadCaseById(conn, ctx, caseId);
            }
        });
    }

    public Map<String, Object> decideWithdrawal(final Hrm07SecurityContext ctx, final UUID caseId, final Map<String, Object> body) {
        final String decision = requireNonBlank(JsonUtil.str(body, "decision"), "decision").toUpperCase(Locale.ROOT);
        if (!"APPROVED".equals(decision) && !"REJECTED".equals(decision)) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", "decision must be APPROVED or REJECTED.");
        }
        final String reason = JsonUtil.str(body, "reason");
        if ("REJECTED".equals(decision) && (reason == null || reason.isEmpty())) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", "Mandatory reason is required to reject withdrawal.");
        }

        final UUID[] empHolder = new UUID[1];
        final String[] lwdHolder = new String[1];
        Map<String, Object> res = core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                CaseHeader c = loadCaseHeader(conn, ctx.getTenantId(), caseId);
                if (isSelf(ctx, c)) {
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden", "Cannot decide own withdrawal.");
                }
                UUID delId = ctx.isDelegateEligibleRole() ? findActiveDelegationId(conn, ctx.getTenantId(), ctx.getUserId(), caseId) : null;
                if (!ctx.isPrincipal() && !ctx.isHrManager() && delId == null) {
                    throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                            "Only R05, valid R05 delegate, or R17 may decide withdrawal requests.");
                }
                if (!ExitStateMachine.WITHDRAWAL_REQUESTED.equals(c.status)) {
                    throw new ProblemJson.ApiException(422, "HRM07_INVALID_TRANSITION", "Unprocessable Entity",
                            "Case is not in WITHDRAWAL_REQUESTED state.");
                }

                if ("APPROVED".equals(decision)) {
                    ExitStateMachine.requireTransition(c.status, ExitStateMachine.WITHDRAWN);
                    try (PreparedStatement upd = conn.prepareStatement(
                            "UPDATE hrm.exit_cases SET status = 'WITHDRAWN', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                            "WHERE tenant_id = ? AND id = ? AND status = 'WITHDRAWAL_REQUESTED'")) {
                        upd.setObject(1, ctx.getUserId());
                        upd.setObject(2, ctx.getTenantId());
                        upd.setObject(3, caseId);
                        upd.executeUpdate();
                    }
                    // Void all clearances (VOIDED)
                    try (PreparedStatement vc = conn.prepareStatement(
                            "UPDATE hrm.exit_clearances SET status = 'VOIDED', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                            "WHERE tenant_id = ? AND exit_case_id = ?")) {
                        vc.setObject(1, ctx.getUserId());
                        vc.setObject(2, ctx.getTenantId());
                        vc.setObject(3, caseId);
                        vc.executeUpdate();
                    }
                    // Cancel provisional HRM-05 hold
                    try (PreparedStatement fnf = conn.prepareStatement(
                            "UPDATE hrm.exit_settlement_inputs SET provisional_status = 'CANCELLED', provisional_cancelled_at = now(), updated_at = now() " +
                            "WHERE tenant_id = ? AND exit_case_id = ?")) {
                        fnf.setObject(1, ctx.getTenantId());
                        fnf.setObject(2, caseId);
                        fnf.executeUpdate();
                    }
                    Map<String, Object> cancelEvt = new LinkedHashMap<String, Object>();
                    cancelEvt.put("eventType", "EmployeeAccessRevocationCancelled");
                    cancelEvt.put("source", "HRM-07");
                    cancelEvt.put("exitCaseId", caseId.toString());
                    cancelEvt.put("employeeRef", c.employeeId.toString());
                    core.insertOutbox(conn, ctx.getTenantId(), "EXIT_CASE", caseId, "EmployeeAccessRevocationCancelled", cancelEvt);

                    insertApprovalRow(conn, ctx, caseId, "WITHDRAWAL_DECISION", "APPROVED", delId, c.approvedLwd, null, null, null, reason, null, null, null);
                    core.writeStageHistory(conn, ctx, caseId, c.status, ExitStateMachine.WITHDRAWN, "WITHDRAWAL_APPROVED",
                            reason != null ? reason : "Withdrawal approved; clearances voided");
                    core.writeAudit(conn, ctx, "HRM07_WITHDRAWAL_APPROVED", "EXIT_CASE", caseId, "SUCCESS", "{}");
                } else {
                    // Reject withdrawal -> restore exact prior_active_state WITHOUT voiding clearances
                    String restoreState = c.priorActiveState != null ? c.priorActiveState : ExitStateMachine.CLEARANCE_IN_PROGRESS;
                    ExitStateMachine.requireTransition(c.status, restoreState);
                    try (PreparedStatement upd = conn.prepareStatement(
                            "UPDATE hrm.exit_cases SET status = ?, prior_active_state = NULL, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                            "WHERE tenant_id = ? AND id = ? AND status = 'WITHDRAWAL_REQUESTED'")) {
                        upd.setString(1, restoreState);
                        upd.setObject(2, ctx.getUserId());
                        upd.setObject(3, ctx.getTenantId());
                        upd.setObject(4, caseId);
                        upd.executeUpdate();
                    }
                    insertApprovalRow(conn, ctx, caseId, "WITHDRAWAL_DECISION", "REJECTED", delId, c.approvedLwd, c.approvedLwd, null, null, reason, null, null, null);
                    core.writeStageHistory(conn, ctx, caseId, c.status, restoreState, "WITHDRAWAL_REJECTED", reason);
                    core.writeAudit(conn, ctx, "HRM07_WITHDRAWAL_REJECTED", "EXIT_CASE", caseId, "SUCCESS",
                            "{\"restoredState\":\"" + restoreState + "\"}");
                }
                if ("APPROVED".equals(decision)) {
                    empHolder[0] = c.employeeId;
                }
                return core.loadCaseById(conn, ctx, caseId);
            }
        });
        if (empHolder[0] != null) {
            core.getDownstreamClient().notifyHrm01StatusHandoff(ctx, empHolder[0], caseId, "ACTIVE", null, null, "hrm07-wd-h1-" + caseId);
            core.getDownstreamClient().notifyHrm05ProvisionalExit(ctx, empHolder[0], caseId, "CANCEL_HOLD", null, reason, "hrm07-wd-h5-" + caseId);
        }
        return res;
    }

    public Map<String, Object> reverseTerminationOrAbsconding(final Hrm07SecurityContext ctx, final UUID caseId, final Map<String, Object> body) {
        final String reason = requireNonBlank(JsonUtil.str(body, "reason"), "reason");
        final UUID[] empHolder = new UUID[1];
        final String[] lwdHolder = new String[1];
        Map<String, Object> res = core.executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                CaseHeader c = loadCaseHeader(conn, ctx.getTenantId(), caseId);
                if (isSelf(ctx, c)) {
                    throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden", "Cannot reverse own case.");
                }
                UUID delId = ctx.isDelegateEligibleRole() ? findActiveDelegationId(conn, ctx.getTenantId(), ctx.getUserId(), caseId) : null;
                if (ExitStateMachine.isR05OrDelegateOnlyType(c.separationType)) {
                    if (!ctx.isPrincipal() && delId == null) {
                        core.writeAudit(conn, ctx, "HRM07_SOD_REFUSED", "EXIT_CASE", caseId, "DENIED",
                                "{\"rule\":\"R05_OR_DELEGATE_ONLY_REVERSAL\"}");
                        throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                                "Reversal of " + c.separationType + " is restricted to Principal (R05) or a valid R05 delegate ONLY (403 for R17).");
                    }
                } else if ("DEATH_IN_SERVICE".equals(c.separationType)) {
                    if (!ctx.isPrincipal() && !ctx.isHrManager() && delId == null) {
                        throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden", "Not authorized to reverse erroneous DEATH_IN_SERVICE.");
                    }
                } else {
                    throw new ProblemJson.ApiException(422, "HRM07_REVERSAL_NOT_APPLICABLE", "Unprocessable Entity",
                            "Use withdrawal workflow for voluntary/statutory separations; reversal applies to TERMINATION, ABSCONDING, or erroneous DEATH_IN_SERVICE.");
                }

                ExitStateMachine.requireTransition(c.status, ExitStateMachine.REVERSED);
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET status = 'REVERSED', restore_emitted_at = now(), " +
                        "updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status IN ('APPROVED_ON_NOTICE','CLEARANCE_IN_PROGRESS','READY_FOR_CLOSURE')")) {
                    upd.setObject(1, ctx.getUserId());
                    upd.setObject(2, ctx.getTenantId());
                    upd.setObject(3, caseId);
                    if (upd.executeUpdate() == 0) {
                        throw new ProblemJson.ApiException(422, "HRM07_INVALID_TRANSITION", "Unprocessable Entity",
                                "Pre-closure reversal is only allowed before CLOSED_SEPARATED.");
                    }
                }
                // Void clearances
                try (PreparedStatement vc = conn.prepareStatement(
                        "UPDATE hrm.exit_clearances SET status = 'VOIDED', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND exit_case_id = ?")) {
                    vc.setObject(1, ctx.getUserId());
                    vc.setObject(2, ctx.getTenantId());
                    vc.setObject(3, caseId);
                    vc.executeUpdate();
                }
                // Cancel HRM-05 provisional hold
                try (PreparedStatement fnf = conn.prepareStatement(
                        "UPDATE hrm.exit_settlement_inputs SET provisional_status = 'CANCELLED', provisional_cancelled_at = now(), updated_at = now() " +
                        "WHERE tenant_id = ? AND exit_case_id = ?")) {
                    fnf.setObject(1, ctx.getTenantId());
                    fnf.setObject(2, caseId);
                    fnf.executeUpdate();
                }
                // Emit EmployeeAccessRestoreRequested to CADM-02 via sys.outbox_events (US-014 / US-047)
                Map<String, Object> restoreEvt = new LinkedHashMap<String, Object>();
                restoreEvt.put("eventId", "EVT-HRM07-RST-" + caseId.toString().substring(0, 8));
                restoreEvt.put("eventType", "EmployeeAccessRestoreRequested");
                restoreEvt.put("source", "HRM-07");
                restoreEvt.put("correlationId", ctx.getCorrelationId());
                restoreEvt.put("tenantId", ctx.getTenantId().toString());
                restoreEvt.put("campusId", c.collegeId.toString());
                restoreEvt.put("exitCaseId", caseId.toString());
                restoreEvt.put("employeeRef", c.employeeId.toString());
                restoreEvt.put("reversalReasonRef", Hrm07SecurityMasker.maskSensitive(reason));
                core.insertOutbox(conn, ctx.getTenantId(), "EXIT_CASE", caseId, "EmployeeAccessRestoreRequested", restoreEvt);

                insertApprovalRow(conn, ctx, caseId, "TERMINATION_REVERSAL", "REVERSED", delId, c.approvedLwd, null, null, null, reason, null, null, null);
                core.writeStageHistory(conn, ctx, caseId, c.status, ExitStateMachine.REVERSED, "TERMINATION_REVERSED", reason);
                core.writeAudit(conn, ctx, "HRM07_CASE_REVERSED", "EXIT_CASE", caseId, "SUCCESS",
                        "{\"separationType\":\"" + c.separationType + "\",\"restoreEventEmitted\":true}");
                Map<String, Object> loaded = core.loadCaseById(conn, ctx, caseId);
                loaded.put("_empIdForHandoff", c.employeeId.toString());
                return loaded;
            }
        });
        if (res != null && res.get("_empIdForHandoff") != null) {
            UUID empId = UUID.fromString(String.valueOf(res.remove("_empIdForHandoff")));
            core.getDownstreamClient().notifyHrm01StatusHandoff(ctx, empId, caseId, "ACTIVE", null, null, "hrm07-rev-h1-" + caseId);
            core.getDownstreamClient().notifyHrm05ProvisionalExit(ctx, empId, caseId, "CANCEL_HOLD", null, reason, "hrm07-rev-h5-" + caseId);
        }
        return res;
    }

    // =========================================================================
    // Internal Helpers
    // =========================================================================

    private void generateClearancesForCase(Connection conn, Hrm07SecurityContext ctx, CaseHeader c, boolean isHostelResident) throws SQLException {
        String sql = "SELECT id, unit_code, unit_name, owning_role_code, scope_level, applicability_rule_json::text " +
                "FROM hrm.exit_clearance_units WHERE tenant_id = ? AND status = 'ACTIVE' ORDER BY display_order ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, ctx.getTenantId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    UUID unitId = (UUID) rs.getObject("id");
                    String unitCode = rs.getString("unit_code");
                    String unitName = rs.getString("unit_name");
                    String owningRole = rs.getString("owning_role_code");
                    String scopeLevel = rs.getString("scope_level");
                    @SuppressWarnings("unchecked")
                    Map<String, Object> rule = (Map<String, Object>) JsonUtil.parseAny(rs.getString(6));

                    boolean applicable = true;
                    String trace = "APPLICABLE:allCadres";
                    if (rule != null) {
                        if (Boolean.TRUE.equals(rule.get("requiresHostelResident")) && !isHostelResident) {
                            applicable = false;
                            trace = "NOT_APPLICABLE:not_hostel_resident";
                        } else if (rule.get("cadres") instanceof List) {
                            List<?> cadres = (List<?>) rule.get("cadres");
                            boolean match = false;
                            for (Object o : cadres) {
                                if (c.staffCategory != null && c.staffCategory.equalsIgnoreCase(String.valueOf(o))) {
                                    match = true;
                                    break;
                                }
                            }
                            if (!match) {
                                applicable = false;
                                trace = "NOT_APPLICABLE:cadre_" + c.staffCategory;
                            } else {
                                trace = "APPLICABLE:cadre_" + c.staffCategory;
                            }
                        }
                    }

                    try (PreparedStatement ins = conn.prepareStatement(
                            "INSERT INTO hrm.exit_clearances (tenant_id, exit_case_id, unit_id, unit_code, unit_name, " +
                            "owning_role_code, scope_level, college_id, department_id, status, applicability_trace, created_by) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (tenant_id, exit_case_id, unit_code) DO NOTHING")) {
                        ins.setObject(1, ctx.getTenantId());
                        ins.setObject(2, c.id);
                        ins.setObject(3, unitId);
                        ins.setString(4, unitCode);
                        ins.setString(5, unitName);
                        ins.setString(6, owningRole);
                        ins.setString(7, scopeLevel);
                        ins.setObject(8, c.collegeId);
                        ins.setObject(9, "DEPT".equals(scopeLevel) ? c.departmentId : null);
                        ins.setString(10, applicable ? "PENDING" : "NOT_APPLICABLE");
                        ins.setString(11, trace);
                        ins.setObject(12, ctx.getUserId());
                        ins.executeUpdate();
                    }
                }
            }
        }
    }

    private void insertApprovalRow(Connection conn, Hrm07SecurityContext ctx, UUID caseId, String stage, String decision,
                                   UUID delegationId, LocalDate prevLwd, LocalDate newLwd, Integer waived, Integer buyout,
                                   String reason, String extRef, LocalDate extDate, UUID extDoc) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.exit_approvals (tenant_id, exit_case_id, approval_stage, decision, actor_id, actor_role, " +
                "delegation_id, previous_lwd, new_lwd, waived_days, buyout_recovery_days, reason, " +
                "external_approval_ref, external_resolution_date, external_doc_ref, created_by) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, caseId);
            ps.setString(3, stage);
            ps.setString(4, decision);
            ps.setObject(5, ctx.getUserId());
            ps.setString(6, ctx.getRoleCode());
            ps.setObject(7, delegationId);
            ps.setDate(8, prevLwd == null ? null : Date.valueOf(prevLwd));
            ps.setDate(9, newLwd == null ? null : Date.valueOf(newLwd));
            ps.setObject(10, waived);
            ps.setObject(11, buyout);
            ps.setString(12, Hrm07SecurityMasker.maskSensitive(reason));
            ps.setString(13, extRef);
            ps.setDate(14, extDate == null ? null : Date.valueOf(extDate));
            ps.setObject(15, extDoc);
            ps.setObject(16, ctx.getUserId());
            ps.executeUpdate();
        }
    }

    static UUID findActiveDelegationId(Connection conn, UUID tenantId, UUID userId, UUID caseId) throws SQLException {
        String sql = "SELECT id FROM hrm.exit_approval_delegations " +
                "WHERE tenant_id = ? AND delegate_user_id = ? AND status = 'ACTIVE' AND revoked_at IS NULL " +
                "  AND now() BETWEEN starts_at AND ends_at " +
                "  AND (delegation_type = 'TIME_BOUND' OR (delegation_type = 'ONE_CASE' AND case_id = ?)) " +
                "ORDER BY created_at DESC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, tenantId);
            ps.setObject(2, userId);
            ps.setObject(3, caseId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? (UUID) rs.getObject("id") : null;
            }
        }
    }

    static final class CaseHeader {
        UUID id, employeeId, employeeUserId, collegeId, departmentId, approvedBy, externalRecordedBy;
        String caseNumber, employeeNo, staffCategory, separationType, status, priorActiveState, externalBoardRef;
        LocalDate dateOfJoining, submittedDateIst, proposedLwd, approvedLwd;
        int policyNoticeDays, waivedDays, buyoutRecoveryDays, rowVersion;
        Timestamp revocationAckedAt;
    }

    static CaseHeader loadCaseHeader(Connection conn, UUID tenantId, UUID caseId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, case_number, employee_id, employee_user_id, employee_no, college_id, department_id, staff_category, " +
                "date_of_joining, separation_type, status, prior_active_state, policy_notice_days, submitted_date_ist, " +
                "proposed_lwd, approved_lwd, waived_days, buyout_recovery_days, approved_by, external_board_ref, " +
                "external_approval_recorded_by, revocation_acked_at, row_version " +
                "FROM hrm.exit_cases WHERE tenant_id = ? AND id = ? LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, caseId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ProblemJson.ApiException(404, "HRM07_CASE_NOT_FOUND", "Not Found", "Exit case not found.");
                }
                CaseHeader c = new CaseHeader();
                c.id = (UUID) rs.getObject("id");
                c.caseNumber = rs.getString("case_number");
                c.employeeId = (UUID) rs.getObject("employee_id");
                c.employeeUserId = (UUID) rs.getObject("employee_user_id");
                c.employeeNo = rs.getString("employee_no");
                c.collegeId = (UUID) rs.getObject("college_id");
                c.departmentId = (UUID) rs.getObject("department_id");
                c.staffCategory = rs.getString("staff_category");
                c.dateOfJoining = toLocalDate(rs.getDate("date_of_joining"));
                c.separationType = rs.getString("separation_type");
                c.status = rs.getString("status");
                c.priorActiveState = rs.getString("prior_active_state");
                c.policyNoticeDays = rs.getInt("policy_notice_days");
                c.submittedDateIst = toLocalDate(rs.getDate("submitted_date_ist"));
                c.proposedLwd = toLocalDate(rs.getDate("proposed_lwd"));
                c.approvedLwd = toLocalDate(rs.getDate("approved_lwd"));
                c.waivedDays = rs.getInt("waived_days");
                c.buyoutRecoveryDays = rs.getInt("buyout_recovery_days");
                c.approvedBy = (UUID) rs.getObject("approved_by");
                c.externalBoardRef = rs.getString("external_board_ref");
                c.externalRecordedBy = (UUID) rs.getObject("external_approval_recorded_by");
                c.revocationAckedAt = rs.getTimestamp("revocation_acked_at");
                c.rowVersion = rs.getInt("row_version");
                return c;
            }
        }
    }

    static boolean isSelf(Hrm07SecurityContext ctx, CaseHeader c) {
        return (c.employeeUserId != null && c.employeeUserId.equals(ctx.getUserId()))
                || (ctx.getEmployeeId() != null && ctx.getEmployeeId().equals(c.employeeId));
    }

    private static LocalDate toLocalDate(Date d) { return d == null ? null : d.toLocalDate(); }

    private static String requireNonBlank(String val, String field) {
        if (val == null || val.trim().isEmpty()) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", field + " is required.");
        }
        return val.trim();
    }

    private static UUID parseRequiredUuid(String raw, String field) {
        String s = requireNonBlank(raw, field);
        try { return UUID.fromString(s); }
        catch (IllegalArgumentException ex) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", "Invalid UUID for " + field);
        }
    }

    private static UUID parseOptionalUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try { return UUID.fromString(raw.trim()); } catch (IllegalArgumentException ex) { return null; }
    }

    private static LocalDate parseOptionalDate(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try { return LocalDate.parse(raw.trim()); }
        catch (Exception ex) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", "Invalid ISO date: " + raw);
        }
    }

    private static Instant parseInstantOr(String raw, Instant def) {
        if (raw == null || raw.trim().isEmpty()) return def;
        try { return Instant.parse(raw.trim()); } catch (Exception ex) { return def; }
    }
}
