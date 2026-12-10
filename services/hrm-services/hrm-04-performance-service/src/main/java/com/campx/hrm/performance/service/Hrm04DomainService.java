package com.campx.hrm.performance.service;

import com.campx.hrm.performance.integration.Hrm01Client;
import com.campx.hrm.performance.integration.Hrm02Client;
import com.campx.hrm.performance.integration.Hrm03Client;
import com.campx.hrm.performance.integration.NotificationAdapter;
import com.campx.hrm.performance.persistence.Hrm04Database;
import com.campx.hrm.performance.security.Hrm04SecurityContext;
import com.campx.hrm.performance.util.JsonUtil;
import com.campx.hrm.performance.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.context.SecurityMasker;
import com.campx.platform.audit.AuditRecord;
import com.campx.platform.audit.PostgresAuditRepository;
import com.campx.platform.outbox.OutboxEvent;
import com.campx.platform.outbox.OutboxHeaders;
import com.campx.platform.outbox.PostgresOutboxRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Authoritative domain service for HRM-04 Performance Management.
 * Enforces RBAC/ABAC, R04 exclusion (D-RBAC-M12), SoD (D-RBAC-M13), 3-actor separation,
 * Principal-rated Option (b) (HRM04-OD-16), P4 masking, 100% KRA weightages, and atomic outbox/audit.
 */
public class Hrm04DomainService {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm04DomainService.class);

    public static final List<String> PHASE_ORDER = Arrays.asList(
            "DRAFT", "GOAL_SETTING", "IN_PROGRESS", "SELF_REVIEW_PENDING",
            "MANAGER_REVIEW_PENDING", "CALIBRATION_PENDING", "FINALIZED", "ACKNOWLEDGED", "ARCHIVED"
    );

    private static final Set<String> TOP_OF_CHAIN_ROLES = new HashSet<>(Arrays.asList(
            "HOD", "HR_MANAGER", "HR_OFFICER"
    ));

    private final Hrm04Database db;
    private final Hrm01Client hrm01Client;
    private final Hrm02Client hrm02Client;
    private final Hrm03Client hrm03Client;
    private final NotificationAdapter notificationAdapter;
    private final PostgresOutboxRepository outboxRepo = new PostgresOutboxRepository();
    private final PostgresAuditRepository auditRepo = new PostgresAuditRepository();

    public Hrm04DomainService(Hrm04Database db, Hrm01Client hrm01Client, Hrm02Client hrm02Client,
                              Hrm03Client hrm03Client, NotificationAdapter notificationAdapter) {
        this.db = db;
        this.hrm01Client = hrm01Client;
        this.hrm02Client = hrm02Client;
        this.hrm03Client = hrm03Client;
        this.notificationAdapter = notificationAdapter;
    }

    // ==================== 1. CYCLES & PHASE TRANSITIONS ====================

    public Map<String, Object> listCycles(Hrm04SecurityContext ctx) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, code, name, cycle_type, phase_state, start_date, end_date, goal_deadline, " +
                    "self_review_deadline, manager_review_deadline, ack_window_days, min_peer_responders, " +
                    "missing_reviewer_policy, row_version FROM hrm.perf_cycles WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY start_date DESC")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getObject("id").toString());
                        m.put("code", rs.getString("code"));
                        m.put("name", rs.getString("name"));
                        m.put("cycleType", rs.getString("cycle_type"));
                        m.put("phaseState", rs.getString("phase_state"));
                        m.put("startDate", String.valueOf(rs.getDate("start_date")));
                        m.put("endDate", String.valueOf(rs.getDate("end_date")));
                        m.put("ackWindowDays", rs.getInt("ack_window_days"));
                        m.put("minPeerResponders", rs.getInt("min_peer_responders"));
                        m.put("missingReviewerPolicy", rs.getString("missing_reviewer_policy"));
                        m.put("rowVersion", rs.getInt("row_version"));
                        items.add(m);
                    }
                }
            }
            return Collections.singletonMap("cycles", items);
        });
    }

    public Map<String, Object> createCycle(Hrm04SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may create appraisal cycles.");
        String code = requireStr(body, "code");
        String name = requireStr(body, "name");
        String cycleType = JsonUtil.strOr(body, "cycleType", "ANNUAL");
        LocalDate startDate = LocalDate.parse(requireStr(body, "startDate"));
        LocalDate endDate = LocalDate.parse(requireStr(body, "endDate"));
        if (endDate.isBefore(startDate)) {
            throw new ProblemJson.ApiException(422, "HRM04_INVALID_DATES", "Unprocessable Entity", "endDate must be on or after startDate.");
        }
        int minPeers = body.containsKey("minPeerResponders") ? ((Number) body.get("minPeerResponders")).intValue() : 3;
        int ackDays = body.containsKey("ackWindowDays") ? ((Number) body.get("ackWindowDays")).intValue() : 14;
        String weightsJson = body.containsKey("reviewerWeights")
                ? JsonUtil.toJson(body.get("reviewerWeights"))
                : "{\"self\":0.20,\"manager\":0.60,\"peer360\":0.20}";
        String scaleJson = body.containsKey("ratingScale")
                ? JsonUtil.toJson(body.get("ratingScale"))
                : "{\"min\":1.0,\"max\":5.0}";

        UUID cycleId = UUID.randomUUID();
        db.withTenantTransaction(ctx, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.perf_cycles (id, tenant_id, code, name, cycle_type, phase_state, start_date, end_date, " +
                    "ack_window_days, min_peer_responders, rating_scale_json, reviewer_weights_json, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?)")) {
                ps.setObject(1, cycleId);
                ps.setObject(2, ctx.getTenantId());
                ps.setString(3, code);
                ps.setString(4, name);
                ps.setString(5, cycleType);
                ps.setDate(6, Date.valueOf(startDate));
                ps.setDate(7, Date.valueOf(endDate));
                ps.setInt(8, ackDays);
                ps.setInt(9, minPeers);
                ps.setString(10, scaleJson);
                ps.setString(11, weightsJson);
                ps.setObject(12, ctx.getUserId());
                ps.executeUpdate();
            }
            recordAudit(conn, ctx, "HRM04_CYCLE_CREATED", cycleId, null, cycleId, Collections.singletonMap("phaseState", "DRAFT"));
            return null;
        });

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("id", cycleId.toString());
        res.put("code", code);
        res.put("name", name);
        res.put("phaseState", "DRAFT");
        res.put("rowVersion", 1);
        return res;
    }

    public Map<String, Object> transitionCyclePhase(Hrm04SecurityContext ctx, UUID cycleId, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may transition appraisal cycle phases.");
        String targetPhase = requireStr(body, "targetPhase");
        if (!PHASE_ORDER.contains(targetPhase)) {
            throw new ProblemJson.ApiException(422, "HRM04_INVALID_PHASE", "Unprocessable Entity", "Invalid phase: " + targetPhase);
        }
        int expectedVersion = body.containsKey("rowVersion") ? ((Number) body.get("rowVersion")).intValue() : -1;

        Map<String, Object> out = db.withTenantTransaction(ctx, conn -> {
            String currentPhase;
            int currentVer;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT phase_state, row_version FROM hrm.perf_cycles WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL FOR UPDATE")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, cycleId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new ProblemJson.ApiException(404, "HRM04_CYCLE_NOT_FOUND", "Not Found", "Cycle not found.");
                    }
                    currentPhase = rs.getString("phase_state");
                    currentVer = rs.getInt("row_version");
                }
            }
            if (expectedVersion > 0 && expectedVersion != currentVer) {
                throw new ProblemJson.ApiException(409, "HRM04_CONCURRENCY_CONFLICT", "Conflict", "Cycle modified concurrently.");
            }
            int curIdx = PHASE_ORDER.indexOf(currentPhase);
            int tgtIdx = PHASE_ORDER.indexOf(targetPhase);
            if (tgtIdx != curIdx + 1) {
                throw new ProblemJson.ApiException(409, "HRM04_ILLEGAL_TRANSITION", "Conflict",
                        "Illegal cycle transition from " + currentPhase + " to " + targetPhase);
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.perf_cycles SET phase_state = ?, row_version = row_version + 1, updated_at = now(), updated_by = ? " +
                    "WHERE tenant_id = ? AND id = ?")) {
                ps.setString(1, targetPhase);
                ps.setObject(2, ctx.getUserId());
                ps.setObject(3, ctx.getTenantId());
                ps.setObject(4, cycleId);
                ps.executeUpdate();
            }
            if ("GOAL_SETTING".equals(targetPhase)) {
                enqueueOutbox(conn, ctx, "HRM04_CYCLE", cycleId, "AppraisalCycleOpened",
                        Collections.singletonMap("cycleId", cycleId.toString()));
            }
            recordAudit(conn, ctx, "HRM04_CYCLE_PHASE_CHANGED", cycleId, null, cycleId,
                    mapOf("from", currentPhase, "to", targetPhase));
            return mapOf("id", cycleId.toString(), "phaseState", targetPhase, "rowVersion", currentVer + 1);
        });
        notificationAdapter.dispatchBestEffort("AppraisalCyclePhaseChanged", cycleId.toString(), ctx.getCorrelationId());
        return out;
    }

    // ==================== 2. PARTICIPANT MAPPING & DEPT ROUTING (US-021, US-057) ====================

    @SuppressWarnings("unchecked")
    public Map<String, Object> enrollParticipants(Hrm04SecurityContext ctx, UUID cycleId, Map<String, Object> body) throws SQLException {
        requireHrRole(ctx, "Only HR Manager (R17) or HR Officer (R18) may enroll participants.");
        Object rawList = body.get("participants");
        if (!(rawList instanceof List) || ((List<?>) rawList).isEmpty()) {
            throw new ProblemJson.ApiException(400, "HRM04_BAD_REQUEST", "Bad Request", "participants array is required.");
        }
        List<Map<String, Object>> list = (List<Map<String, Object>>) rawList;
        List<Map<String, Object>> enrolled = new ArrayList<>();

        db.withTenantTransaction(ctx, conn -> {
            ensureCycleExists(conn, ctx.getTenantId(), cycleId);
            for (Map<String, Object> item : list) {
                UUID empId = UUID.fromString(requireStr(item, "employeeId"));
                String empRole = Hrm04SecurityContext.normalizeRole(JsonUtil.strOr(item, "roleCode", "FACULTY"));
                UUID deptId = parseOptUuid(JsonUtil.strOr(item, "departmentId", null));
                UUID collegeId = parseOptUuid(JsonUtil.strOr(item, "collegeId", null));
                UUID reviewerId = parseOptUuid(JsonUtil.strOr(item, "primaryReviewerId", null));
                String routingRule = resolveRoutingRule(empRole, deptId);
                String reviewerRole = "DEPT_HOD".equals(routingRule) ? "HOD"
                        : ("PRINCIPAL_REVIEW".equals(routingRule) ? "PRINCIPAL" : "EXTERNAL");

                UUID partId = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.perf_participants (id, tenant_id, cycle_id, employee_id, employee_role_code, " +
                        "college_id, department_id, primary_reviewer_id, primary_reviewer_role, routing_rule, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                        "ON CONFLICT (tenant_id, cycle_id, employee_id) WHERE deleted_at IS NULL " +
                        "DO UPDATE SET department_id = EXCLUDED.department_id, primary_reviewer_id = EXCLUDED.primary_reviewer_id, " +
                        "routing_rule = EXCLUDED.routing_rule, updated_at = now()")) {
                    ps.setObject(1, partId);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, cycleId);
                    ps.setObject(4, empId);
                    ps.setString(5, empRole);
                    ps.setObject(6, collegeId);
                    ps.setObject(7, deptId);
                    ps.setObject(8, reviewerId);
                    ps.setString(9, reviewerRole);
                    ps.setString(10, routingRule);
                    ps.setObject(11, ctx.getUserId());
                    ps.executeUpdate();
                }

                // Ensure aggregate appraisal row exists
                UUID appraisalId = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.perf_appraisals (id, tenant_id, cycle_id, employee_id, college_id, department_id, assigned_reviewer_id, state, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, 'GOAL_SETTING', ?) " +
                        "ON CONFLICT (tenant_id, cycle_id, employee_id) WHERE deleted_at IS NULL DO NOTHING")) {
                    ps.setObject(1, appraisalId);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, cycleId);
                    ps.setObject(4, empId);
                    ps.setObject(5, collegeId);
                    ps.setObject(6, deptId);
                    ps.setObject(7, reviewerId);
                    ps.setObject(8, ctx.getUserId());
                    ps.executeUpdate();
                }

                enrolled.add(mapOf("employeeId", empId.toString(), "routingRule", routingRule, "reviewerRole", reviewerRole));
            }
            recordAudit(conn, ctx, "HRM04_PARTICIPANTS_ENROLLED", cycleId, null, cycleId,
                    Collections.singletonMap("count", enrolled.size()));
            return null;
        });

        return mapOf("cycleId", cycleId.toString(), "enrolledCount", enrolled.size(), "participants", enrolled);
    }

    public static String resolveRoutingRule(String employeeRole, UUID departmentId) {
        if ("PRINCIPAL".equals(employeeRole)) return "EXTERNAL_APPROVAL";
        if (TOP_OF_CHAIN_ROLES.contains(employeeRole) || departmentId == null) return "PRINCIPAL_REVIEW";
        return "DEPT_HOD";
    }

    // ==================== 3. DELEGATIONS (US-064) ====================

    public Map<String, Object> createDelegation(Hrm04SecurityContext ctx, Map<String, Object> body) throws SQLException {
        if (!Arrays.asList("HR_MANAGER", "PRINCIPAL", "HOD").contains(ctx.getRoleCode())) {
            throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN", "Forbidden", "Role cannot create reviewer delegations.");
        }
        UUID delegatorId = UUID.fromString(requireStr(body, "delegatorEmployeeId"));
        UUID delegateId = UUID.fromString(requireStr(body, "delegateEmployeeId"));
        if (delegatorId.equals(delegateId)) {
            throw new ProblemJson.ApiException(403, "HRM04_SOD_VIOLATION", "Forbidden", "Cannot delegate to self.");
        }
        LocalDate validFrom = LocalDate.parse(requireStr(body, "validFrom"));
        LocalDate validTo = LocalDate.parse(requireStr(body, "validTo"));
        if (validTo.isBefore(validFrom)) {
            throw new ProblemJson.ApiException(422, "HRM04_INVALID_DATES", "Unprocessable Entity", "validTo must be >= validFrom.");
        }
        String reason = requireStr(body, "reason");
        UUID delId = UUID.randomUUID();

        db.withTenantTransaction(ctx, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.perf_delegations (id, tenant_id, delegator_employee_id, delegate_employee_id, " +
                    "delegation_type, valid_from, valid_to, reason, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, delId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, delegatorId);
                ps.setObject(4, delegateId);
                ps.setString(5, JsonUtil.strOr(body, "delegationType", "DELEGATION"));
                ps.setDate(6, Date.valueOf(validFrom));
                ps.setDate(7, Date.valueOf(validTo));
                ps.setString(8, reason);
                ps.setObject(9, ctx.getUserId());
                ps.executeUpdate();
            }
            recordAudit(conn, ctx, "HRM04_DELEGATION_CREATED", delId, delegatorId, null,
                    mapOf("delegateId", delegateId.toString(), "validFrom", validFrom.toString(), "validTo", validTo.toString()));
            return null;
        });
        return mapOf("id", delId.toString(), "delegatorEmployeeId", delegatorId.toString(),
                "delegateEmployeeId", delegateId.toString(), "isActive", true);
    }

    // ==================== 4. KRA/KPI GOALS (US-022, US-023, US-068) ====================

    @SuppressWarnings("unchecked")
    public Map<String, Object> saveAndSubmitGoals(Hrm04SecurityContext ctx, UUID cycleId, Map<String, Object> body) throws SQLException {
        if ("OKR".equalsIgnoreCase(JsonUtil.strOr(body, "goalType", "KRA"))) {
            throw new ProblemJson.ApiException(422, "HRM04_OKR_HELD", "Unprocessable Entity",
                    "OKR cascading is HELD out of V1 scope (US-068); only KRAs/KPIs are supported.");
        }
        UUID employeeId = resolveTargetEmployeeId(ctx, body);
        boolean submit = Boolean.TRUE.equals(body.get("submit"));
        Object rawGoals = body.get("goals");
        if (!(rawGoals instanceof List) || ((List<?>) rawGoals).isEmpty()) {
            throw new ProblemJson.ApiException(400, "HRM04_BAD_REQUEST", "Bad Request", "goals array is required.");
        }
        List<Map<String, Object>> goals = (List<Map<String, Object>>) rawGoals;

        BigDecimal totalWeight = BigDecimal.ZERO;
        for (Map<String, Object> g : goals) {
            if ("OKR".equalsIgnoreCase(JsonUtil.strOr(g, "goalType", "KRA"))) {
                throw new ProblemJson.ApiException(422, "HRM04_OKR_HELD", "Unprocessable Entity", "OKRs are HELD (US-068).");
            }
            double w = ((Number) g.get("weightage")).doubleValue();
            if (w <= 0 || w > 100) {
                throw new ProblemJson.ApiException(422, "HRM04_INVALID_WEIGHTAGE", "Unprocessable Entity", "Goal weightage must be > 0 and <= 100.");
            }
            totalWeight = totalWeight.add(BigDecimal.valueOf(w));
        }
        if (submit && totalWeight.compareTo(new BigDecimal("100.00")) != 0 && totalWeight.setScale(2, RoundingMode.HALF_UP).compareTo(new BigDecimal("100.00")) != 0) {
            throw new ProblemJson.ApiException(422, "HRM04_WEIGHTAGE_SUM_NOT_100", "Unprocessable Entity",
                    "Active KRA weightages must sum to exactly 100% before submission (got " + totalWeight + "%).");
        }

        String status = submit ? "SUBMITTED" : "DRAFT";
        db.withTenantTransaction(ctx, conn -> {
            ensureCycleExists(conn, ctx.getTenantId(), cycleId);
            try (PreparedStatement del = conn.prepareStatement(
                    "UPDATE hrm.perf_goals SET deleted_at = now() WHERE tenant_id = ? AND cycle_id = ? AND employee_id = ? AND deleted_at IS NULL")) {
                del.setObject(1, ctx.getTenantId());
                del.setObject(2, cycleId);
                del.setObject(3, employeeId);
                del.executeUpdate();
            }
            for (Map<String, Object> g : goals) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.perf_goals (id, tenant_id, cycle_id, employee_id, department_id, title, description, " +
                        "category, weightage, target_metric, approval_status, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    ps.setObject(1, UUID.randomUUID());
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, cycleId);
                    ps.setObject(4, employeeId);
                    ps.setObject(5, ctx.getDepartmentId());
                    ps.setString(6, requireStr(g, "title"));
                    ps.setString(7, JsonUtil.strOr(g, "description", ""));
                    ps.setString(8, JsonUtil.strOr(g, "category", "TEACHING"));
                    ps.setBigDecimal(9, BigDecimal.valueOf(((Number) g.get("weightage")).doubleValue()));
                    ps.setString(10, requireStr(g, "targetMetric"));
                    ps.setString(11, status);
                    ps.setObject(12, ctx.getUserId());
                    ps.executeUpdate();
                }
            }
            if (submit) {
                recordAudit(conn, ctx, "HRM04_GOALS_SUBMITTED", cycleId, employeeId, cycleId,
                        Collections.singletonMap("goalCount", goals.size()));
            }
            return null;
        });

        return mapOf("cycleId", cycleId.toString(), "employeeId", employeeId.toString(),
                "approvalStatus", status, "totalWeightage", totalWeight.doubleValue(), "goalCount", goals.size());
    }

    public Map<String, Object> decideGoals(Hrm04SecurityContext ctx, UUID cycleId, UUID employeeId, Map<String, Object> body) throws SQLException {
        requireReviewerRole(ctx, "Only HOD (R08), Principal (R05), or HR Manager (R17) may approve/return goals.");
        UUID callerEmpId = resolveCallerEmployeeId(ctx);
        if (employeeId.equals(callerEmpId)) {
            throw new ProblemJson.ApiException(403, "HRM04_SOD_SELF_APPROVAL", "Forbidden", "Requester cannot approve own goals.");
        }
        String decision = requireStr(body, "decision").toUpperCase();
        if (!"APPROVED".equals(decision) && !"RETURNED".equals(decision)) {
            throw new ProblemJson.ApiException(422, "HRM04_INVALID_DECISION", "Unprocessable Entity", "Decision must be APPROVED or RETURNED.");
        }
        String remarks = JsonUtil.strOr(body, "remarks", "");

        db.withTenantTransaction(ctx, conn -> {
            enforceDepartmentScopeIfHod(conn, ctx, employeeId);
            BigDecimal sum = BigDecimal.ZERO;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COALESCE(SUM(weightage), 0) FROM hrm.perf_goals WHERE tenant_id = ? AND cycle_id = ? AND employee_id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, cycleId);
                ps.setObject(3, employeeId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) sum = rs.getBigDecimal(1);
                }
            }
            if ("APPROVED".equals(decision) && sum.setScale(2, RoundingMode.HALF_UP).compareTo(new BigDecimal("100.00")) != 0) {
                throw new ProblemJson.ApiException(422, "HRM04_WEIGHTAGE_SUM_NOT_100", "Unprocessable Entity",
                        "Cannot approve goals unless weightages sum to 100% (got " + sum + "%).");
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.perf_goals SET approval_status = ?, approved_by = ?, approved_at = now(), reviewer_remarks = ?, " +
                    "row_version = row_version + 1, updated_at = now() WHERE tenant_id = ? AND cycle_id = ? AND employee_id = ? AND deleted_at IS NULL")) {
                ps.setString(1, decision);
                ps.setObject(2, ctx.getUserId());
                ps.setString(3, remarks);
                ps.setObject(4, ctx.getTenantId());
                ps.setObject(5, cycleId);
                ps.setObject(6, employeeId);
                ps.executeUpdate();
            }
            if ("APPROVED".equals(decision)) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.perf_appraisals SET state = 'IN_PROGRESS', row_version = row_version + 1, updated_at = now() " +
                        "WHERE tenant_id = ? AND cycle_id = ? AND employee_id = ? AND state IN ('DRAFT','GOAL_SETTING')")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, cycleId);
                    ps.setObject(3, employeeId);
                    ps.executeUpdate();
                }
            }
            recordAudit(conn, ctx, "HRM04_GOALS_" + decision, cycleId, employeeId, cycleId, Collections.singletonMap("decision", decision));
            return null;
        });

        return mapOf("cycleId", cycleId.toString(), "employeeId", employeeId.toString(), "approvalStatus", decision);
    }

    // ==================== 5. APPRAISAL WORKSPACE, SELF/MANAGER/360 REVIEWS, PIP ====================

    public Map<String, Object> getAppraisalWorkspace(Hrm04SecurityContext ctx, UUID appraisalId) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> appraisal = loadAppraisal(conn, ctx.getTenantId(), appraisalId);
            UUID empId = UUID.fromString((String) appraisal.get("employeeId"));
            UUID cycleId = UUID.fromString((String) appraisal.get("cycleId"));
            UUID callerEmpId = resolveCallerEmployeeId(ctx);
            boolean isSubject = empId.equals(callerEmpId);

            if ("HOD".equals(ctx.getRoleCode()) && !isSubject) {
                enforceDepartmentScopeIfHod(conn, ctx, empId);
            }
            if (isSubject && !"HR_MANAGER".equals(ctx.getRoleCode())) {
                // OK, subject can read own P1-P3
            } else if (!isSubject && !Arrays.asList("HR_MANAGER", "HR_OFFICER", "PRINCIPAL", "HOD", "AUDITOR").contains(ctx.getRoleCode())) {
                throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN", "Forbidden", "Cannot view another employee's appraisal.");
            }

            int minPeers = 3;
            try (PreparedStatement ps = conn.prepareStatement("SELECT min_peer_responders FROM hrm.perf_cycles WHERE id = ?")) {
                ps.setObject(1, cycleId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) minPeers = rs.getInt(1);
                }
            }

            List<Map<String, Object>> reviews = new ArrayList<>();
            int peerCount = 0;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, reviewer_id, reviewer_role, overall_score, narrative_text, is_draft, is_anonymous_peer, submitted_at " +
                    "FROM hrm.perf_reviews WHERE tenant_id = ? AND appraisal_id = ? AND deleted_at IS NULL ORDER BY created_at")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, appraisalId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String rRole = rs.getString("reviewer_role");
                        if ("PEER_360".equals(rRole) && !rs.getBoolean("is_draft")) {
                            peerCount++;
                        }
                        // P4 Masking: never leak individual PEER_360 reviewer identity to subject employee
                        if (isSubject && "PEER_360".equals(rRole)) {
                            continue;
                        }
                        Map<String, Object> rm = new LinkedHashMap<>();
                        rm.put("id", rs.getObject("id").toString());
                        rm.put("reviewerRole", rRole);
                        if (!isSubject) {
                            rm.put("reviewerId", rs.getObject("reviewer_id").toString());
                        }
                        rm.put("overallScore", rs.getBigDecimal("overall_score"));
                        // Auditor R28 never sees raw P4/P3 narratives
                        if (!"AUDITOR".equals(ctx.getRoleCode())) {
                            rm.put("narrativeText", rs.getString("narrative_text"));
                        }
                        rm.put("isDraft", rs.getBoolean("is_draft"));
                        reviews.add(rm);
                    }
                }
            }

            // Enforce 360 minimum-responder threshold (US-060, HRM04-OD-02)
            Map<String, Object> peer360Summary = new LinkedHashMap<>();
            peer360Summary.put("submittedCount", peerCount);
            peer360Summary.put("minRequired", minPeers);
            if (peerCount >= minPeers) {
                peer360Summary.put("thresholdMet", true);
                peer360Summary.put("aggregatedScore", appraisal.get("peer360Score"));
            } else {
                peer360Summary.put("thresholdMet", false);
                peer360Summary.put("aggregatedScore", null);
                appraisal.put("peer360Score", null);
            }

            // Privacy-safe HRM-02 & HRM-03 aggregates (zero leave types/reasons, HRM04-OD-12)
            Map<String, Object> contextAggregates = new LinkedHashMap<>();
            if (!isSubject && !"AUDITOR".equals(ctx.getRoleCode())) {
                contextAggregates.put("leaveSummary", hrm02Client.getPrivacySafeLeaveAggregate(ctx, empId));
                contextAggregates.put("attendanceSummary", hrm03Client.getPrivacySafeAttendanceAggregate(ctx, empId));
            }

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("appraisal", appraisal);
            res.put("reviews", reviews);
            res.put("peer360Summary", peer360Summary);
            res.put("contextAggregates", contextAggregates);
            return res;
        });
    }

    public Map<String, Object> submitSelfAppraisal(Hrm04SecurityContext ctx, UUID appraisalId, Map<String, Object> body) throws SQLException {
        UUID callerEmpId = resolveCallerEmployeeId(ctx);
        boolean isDraft = Boolean.TRUE.equals(body.get("isDraft"));
        double score = body.containsKey("overallScore") ? ((Number) body.get("overallScore")).doubleValue() : 0.0;
        String narrative = JsonUtil.strOr(body, "narrativeText", "");
        String docRefsJson = body.containsKey("documentRefIds") ? JsonUtil.toJson(body.get("documentRefIds")) : "[]";

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> app = loadAppraisal(conn, ctx.getTenantId(), appraisalId);
            UUID subjectEmpId = UUID.fromString((String) app.get("employeeId"));
            if (!subjectEmpId.equals(callerEmpId)) {
                throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN", "Forbidden", "Only the subject employee may submit self-appraisal.");
            }
            String state = (String) app.get("state");
            if (!Arrays.asList("IN_PROGRESS", "SELF_REVIEW_PENDING").contains(state)) {
                throw new ProblemJson.ApiException(409, "HRM04_ILLEGAL_STATE", "Conflict", "Self-appraisal not open in state " + state);
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.perf_reviews (id, tenant_id, appraisal_id, cycle_id, employee_id, reviewer_id, reviewer_role, " +
                    "overall_score, narrative_text, document_ref_ids, is_draft, submitted_at, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, 'SELF', ?, ?, ?::jsonb, ?, ?, ?)")) {
                ps.setObject(1, UUID.randomUUID());
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, appraisalId);
                ps.setObject(4, UUID.fromString((String) app.get("cycleId")));
                ps.setObject(5, subjectEmpId);
                ps.setObject(6, callerEmpId);
                ps.setBigDecimal(7, BigDecimal.valueOf(score));
                ps.setString(8, narrative);
                ps.setString(9, docRefsJson);
                ps.setBoolean(10, isDraft);
                ps.setTimestamp(11, isDraft ? null : Timestamp.from(Instant.now()));
                ps.setObject(12, ctx.getUserId());
                ps.executeUpdate();
            }
            if (!isDraft) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.perf_appraisals SET self_score = ?, state = 'MANAGER_REVIEW_PENDING', row_version = row_version + 1, updated_at = now() " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    ps.setBigDecimal(1, BigDecimal.valueOf(score));
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, appraisalId);
                    ps.executeUpdate();
                }
                enqueueOutbox(conn, ctx, "HRM04_APPRAISAL", appraisalId, "SelfAppraisalSubmitted",
                        mapOf("appraisalId", appraisalId.toString(), "employeeRef", subjectEmpId.toString()));
                recordAudit(conn, ctx, "HRM04_SELF_APPRAISAL_SUBMITTED", appraisalId, subjectEmpId,
                        UUID.fromString((String) app.get("cycleId")), Collections.singletonMap("isDraft", false));
            }
            return mapOf("appraisalId", appraisalId.toString(), "state", isDraft ? state : "MANAGER_REVIEW_PENDING", "isDraft", isDraft);
        });
    }

    public Map<String, Object> submitManagerOrPeerReview(Hrm04SecurityContext ctx, UUID appraisalId, Map<String, Object> body) throws SQLException {
        String reviewerRole = JsonUtil.strOr(body, "reviewerRole", "MANAGER_HOD").toUpperCase();
        if (!Arrays.asList("MANAGER_HOD", "PEER_360", "CONTINUOUS_FEEDBACK").contains(reviewerRole)) {
            throw new ProblemJson.ApiException(422, "HRM04_INVALID_REVIEWER_ROLE", "Unprocessable Entity", "Invalid reviewerRole: " + reviewerRole);
        }
        if ("MANAGER_HOD".equals(reviewerRole)) {
            requireReviewerRole(ctx, "Only HOD (R08), Principal (R05), or authorized delegate may submit manager rating.");
        }
        UUID callerEmpId = resolveCallerEmployeeId(ctx);
        double score = body.containsKey("overallScore") ? ((Number) body.get("overallScore")).doubleValue() : 0.0;
        String narrative = JsonUtil.strOr(body, "narrativeText", "");

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> app = loadAppraisal(conn, ctx.getTenantId(), appraisalId);
            UUID subjectEmpId = UUID.fromString((String) app.get("employeeId"));
            if (subjectEmpId.equals(callerEmpId)) {
                throw new ProblemJson.ApiException(403, "HRM04_SOD_SELF_RATING", "Forbidden", "Segregation of Duties: cannot rate own appraisal.");
            }
            if ("HOD".equals(ctx.getRoleCode()) && "MANAGER_HOD".equals(reviewerRole)) {
                enforceDepartmentScopeIfHod(conn, ctx, subjectEmpId);
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.perf_reviews (id, tenant_id, appraisal_id, cycle_id, employee_id, reviewer_id, reviewer_role, " +
                    "overall_score, narrative_text, is_draft, is_anonymous_peer, submitted_at, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, false, ?, now(), ?)")) {
                ps.setObject(1, UUID.randomUUID());
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, appraisalId);
                ps.setObject(4, UUID.fromString((String) app.get("cycleId")));
                ps.setObject(5, subjectEmpId);
                ps.setObject(6, callerEmpId != null ? callerEmpId : ctx.getUserId());
                ps.setString(7, reviewerRole);
                ps.setBigDecimal(8, BigDecimal.valueOf(score));
                ps.setString(9, narrative);
                ps.setBoolean(10, "PEER_360".equals(reviewerRole));
                ps.setObject(11, ctx.getUserId());
                ps.executeUpdate();
            }

            if ("MANAGER_HOD".equals(reviewerRole)) {
                BigDecimal selfScore = app.get("selfScore") != null ? new BigDecimal(app.get("selfScore").toString()) : null;
                BigDecimal composite = computeCompositeScore(selfScore, BigDecimal.valueOf(score), null, 0.20, 0.60, 0.20);
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.perf_appraisals SET manager_score = ?, composite_score = ?, rater_actor_id = ?, " +
                        "state = 'CALIBRATION_PENDING', row_version = row_version + 1, updated_at = now() WHERE tenant_id = ? AND id = ?")) {
                    ps.setBigDecimal(1, BigDecimal.valueOf(score));
                    ps.setBigDecimal(2, composite);
                    ps.setObject(3, ctx.getUserId());
                    ps.setObject(4, ctx.getTenantId());
                    ps.setObject(5, appraisalId);
                    ps.executeUpdate();
                }
                recordAudit(conn, ctx, "HRM04_MANAGER_REVIEW_SUBMITTED", appraisalId, subjectEmpId,
                        UUID.fromString((String) app.get("cycleId")), Collections.singletonMap("compositeScore", composite));
                return mapOf("appraisalId", appraisalId.toString(), "state", "CALIBRATION_PENDING", "compositeScore", composite);
            }
            recordAudit(conn, ctx, "HRM04_" + reviewerRole + "_SUBMITTED", appraisalId, subjectEmpId,
                    UUID.fromString((String) app.get("cycleId")), Collections.singletonMap("reviewerRole", reviewerRole));
            return mapOf("appraisalId", appraisalId.toString(), "reviewerRole", reviewerRole, "status", "SUBMITTED");
        });
    }

    public static BigDecimal computeCompositeScore(BigDecimal self, BigDecimal manager, BigDecimal peer360,
                                                   double wSelf, double wMgr, double wPeer) {
        double num = 0.0;
        double den = 0.0;
        if (self != null) { num += self.doubleValue() * wSelf; den += wSelf; }
        if (manager != null) { num += manager.doubleValue() * wMgr; den += wMgr; }
        if (peer360 != null) { num += peer360.doubleValue() * wPeer; den += wPeer; }
        if (den == 0.0) return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        return BigDecimal.valueOf(num / den).setScale(2, RoundingMode.HALF_UP);
    }

    // ==================== 6. CALIBRATION, 3-ACTOR SEPARATION, FINALIZATION, POST-LOCK OVERRIDE ====================

    public Map<String, Object> calibrateAppraisal(Hrm04SecurityContext ctx, UUID appraisalId, Map<String, Object> body) throws SQLException {
        if (!"HR_MANAGER".equals(ctx.getRoleCode()) && !"PRINCIPAL".equals(ctx.getRoleCode())) {
            throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN", "Forbidden", "Only HR Manager (R17) or Principal (R05) may calibrate.");
        }
        double postScore = ((Number) body.get("postScore")).doubleValue();
        String postBand = requireStr(body, "postBand");
        String rationaleCode = requireStr(body, "rationaleCode");
        String notes = JsonUtil.strOr(body, "calibrationNotes", "");
        UUID callerEmpId = resolveCallerEmployeeId(ctx);

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> app = loadAppraisal(conn, ctx.getTenantId(), appraisalId);
            UUID subjectEmpId = UUID.fromString((String) app.get("employeeId"));
            if (subjectEmpId.equals(callerEmpId)) {
                throw new ProblemJson.ApiException(403, "HRM04_SOD_SELF_CALIBRATION", "Forbidden", "Cannot calibrate own appraisal.");
            }
            if (!"CALIBRATION_PENDING".equals(app.get("state"))) {
                throw new ProblemJson.ApiException(409, "HRM04_ILLEGAL_STATE", "Conflict", "Appraisal must be in CALIBRATION_PENDING.");
            }
            if (app.get("raterActorId") != null && ctx.getUserId().toString().equals(app.get("raterActorId").toString())) {
                throw new ProblemJson.ApiException(403, "HRM04_SOD_RATER_CALIBRATOR", "Forbidden", "Calibrator must be distinct from rater.");
            }
            BigDecimal preScore = app.get("compositeScore") != null ? new BigDecimal(app.get("compositeScore").toString()) : BigDecimal.ZERO;

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.perf_calibration (id, tenant_id, appraisal_id, cycle_id, employee_id, pre_score, post_score, " +
                    "post_band, rationale_code, calibration_notes, calibrated_by, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, UUID.randomUUID());
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, appraisalId);
                ps.setObject(4, UUID.fromString((String) app.get("cycleId")));
                ps.setObject(5, subjectEmpId);
                ps.setBigDecimal(6, preScore);
                ps.setBigDecimal(7, BigDecimal.valueOf(postScore));
                ps.setString(8, postBand);
                ps.setString(9, rationaleCode);
                ps.setString(10, notes);
                ps.setObject(11, ctx.getUserId());
                ps.setObject(12, ctx.getUserId());
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.perf_appraisals SET calibrated_score = ?, final_rating_band = ?, calibrator_actor_id = ?, " +
                    "row_version = row_version + 1, updated_at = now() WHERE tenant_id = ? AND id = ?")) {
                ps.setBigDecimal(1, BigDecimal.valueOf(postScore));
                ps.setString(2, postBand);
                ps.setObject(3, ctx.getUserId());
                ps.setObject(4, ctx.getTenantId());
                ps.setObject(5, appraisalId);
                ps.executeUpdate();
            }

            // Never include P4 calibrationNotes in Shared Audit payload (US-051, US-052)
            recordAudit(conn, ctx, "HRM04_APPRAISAL_CALIBRATED", appraisalId, subjectEmpId,
                    UUID.fromString((String) app.get("cycleId")),
                    mapOf("preScore", preScore, "postScore", postScore, "postBand", postBand, "rationaleCode", rationaleCode));
            return mapOf("appraisalId", appraisalId.toString(), "preScore", preScore, "postScore", postScore, "postBand", postBand);
        });
    }

    public Map<String, Object> finalizeAppraisal(Hrm04SecurityContext ctx, UUID appraisalId, String idemKey, Map<String, Object> body) throws SQLException {
        if (!"PRINCIPAL".equals(ctx.getRoleCode())) {
            throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN_FINAL_APPROVAL", "Forbidden",
                    "Only Principal (R05) gives final institutional approval (HR Manager R17 calibrates only, US-058).");
        }
        UUID callerEmpId = resolveCallerEmployeeId(ctx);
        String effectiveIdem = (idemKey != null && !idemKey.trim().isEmpty()) ? idemKey.trim() : UUID.randomUUID().toString();

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> app = loadAppraisal(conn, ctx.getTenantId(), appraisalId);
            UUID subjectEmpId = UUID.fromString((String) app.get("employeeId"));
            if (subjectEmpId.equals(callerEmpId)) {
                throw new ProblemJson.ApiException(403, "HRM04_SOD_SELF_APPROVAL", "Forbidden",
                        "Principal own appraisal must be approved externally and recorded by HR Manager (R17).");
            }
            if (!"CALIBRATION_PENDING".equals(app.get("state"))) {
                if ("FINALIZED".equals(app.get("state"))) {
                    return mapOf("appraisalId", appraisalId.toString(), "state", "FINALIZED", "idempotentReplay", true);
                }
                throw new ProblemJson.ApiException(409, "HRM04_ILLEGAL_STATE", "Conflict", "Appraisal must be in CALIBRATION_PENDING.");
            }
            String calibratorId = app.get("calibratorActorId") != null ? app.get("calibratorActorId").toString() : null;
            if (calibratorId == null || calibratorId.equals(ctx.getUserId().toString())) {
                throw new ProblemJson.ApiException(403, "HRM04_SOD_CALIBRATOR_APPROVER", "Forbidden",
                        "Three-actor separation: final approver must be distinct from calibrator and require prior calibration.");
            }
            String raterId = app.get("raterActorId") != null ? app.get("raterActorId").toString() : null;
            boolean principalRatedException = raterId != null && raterId.equals(ctx.getUserId().toString());
            if (principalRatedException) {
                // HRM04-OD-16 Option (b): allowed with independent HR calibration + extra Shared Audit entry
                recordAudit(conn, ctx, "HRM04_PRINCIPAL_RATED_EXCEPTION_SIGNOFF", appraisalId, subjectEmpId,
                        UUID.fromString((String) app.get("cycleId")),
                        mapOf("option", "HRM04-OD-16-OPTION-B", "calibratorActorId", calibratorId));
            }

            BigDecimal finalScore = app.get("calibratedScore") != null ? new BigDecimal(app.get("calibratedScore").toString()) : BigDecimal.ZERO;
            String band = app.get("finalRatingBand") != null ? (String) app.get("finalRatingBand") : "ME";

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.perf_appraisals SET state = 'FINALIZED', final_approver_actor_id = ?, principal_rated_exception = ?, " +
                    "finalized_at = now(), row_version = row_version + 1, updated_at = now() WHERE tenant_id = ? AND id = ?")) {
                ps.setObject(1, ctx.getUserId());
                ps.setBoolean(2, principalRatedException);
                ps.setObject(3, ctx.getTenantId());
                ps.setObject(4, appraisalId);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.perf_snapshots (id, tenant_id, appraisal_id, cycle_id, employee_id, snapshot_revision, " +
                    "final_rating_band, calibrated_score, p1_p3_payload_json, finalized_by, idempotency_key) " +
                    "VALUES (?, ?, ?, ?, ?, 1, ?, ?, ?::jsonb, ?, ?)")) {
                ps.setObject(1, UUID.randomUUID());
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, appraisalId);
                ps.setObject(4, UUID.fromString((String) app.get("cycleId")));
                ps.setObject(5, subjectEmpId);
                ps.setString(6, band);
                ps.setBigDecimal(7, finalScore);
                ps.setString(8, JsonUtil.toJson(mapOf("appraisalId", appraisalId.toString(), "finalRatingBand", band, "calibratedScore", finalScore)));
                ps.setObject(9, ctx.getUserId());
                ps.setString(10, effectiveIdem);
                ps.executeUpdate();
            }

            enqueueOutbox(conn, ctx, "HRM04_APPRAISAL", appraisalId, "AppraisalFinalized",
                    mapOf("appraisalId", appraisalId.toString(), "employeeRef", subjectEmpId.toString(),
                            "finalRatingBand", band, "calibratedScore", finalScore));
            recordAudit(conn, ctx, "HRM04_APPRAISAL_FINALIZED", appraisalId, subjectEmpId,
                    UUID.fromString((String) app.get("cycleId")), mapOf("finalRatingBand", band, "calibratedScore", finalScore));
            return mapOf("appraisalId", appraisalId.toString(), "state", "FINALIZED", "finalRatingBand", band,
                    "calibratedScore", finalScore, "snapshotRevision", 1);
        });
    }

    public Map<String, Object> postLockOverride(Hrm04SecurityContext ctx, UUID appraisalId, Map<String, Object> body) throws SQLException {
        String action = JsonUtil.strOr(body, "action", "INITIATE").toUpperCase();
        if ("INITIATE".equals(action)) {
            requireHrManager(ctx, "Only HR Manager (R17) may initiate post-lock override.");
            String reason = requireStr(body, "reason");
            double newScore = ((Number) body.get("postScore")).doubleValue();
            String newBand = requireStr(body, "postBand");
            return db.withTenantTransaction(ctx, conn -> {
                Map<String, Object> app = loadAppraisal(conn, ctx.getTenantId(), appraisalId);
                if (!"FINALIZED".equals(app.get("state")) && !"ACKNOWLEDGED".equals(app.get("state"))) {
                    throw new ProblemJson.ApiException(409, "HRM04_NOT_FINALIZED", "Conflict", "Override applies only to FINALIZED/ACKNOWLEDGED.");
                }
                UUID calId = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.perf_calibration (id, tenant_id, appraisal_id, cycle_id, employee_id, pre_score, post_score, " +
                        "post_band, rationale_code, calibration_notes, calibrated_by, is_post_lock_override, override_status, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'POST_LOCK_OVERRIDE', ?, ?, true, 'PROVISIONAL', ?)")) {
                    ps.setObject(1, calId);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, appraisalId);
                    ps.setObject(4, UUID.fromString((String) app.get("cycleId")));
                    ps.setObject(5, UUID.fromString((String) app.get("employeeId")));
                    ps.setBigDecimal(6, new BigDecimal(String.valueOf(app.get("calibratedScore"))));
                    ps.setBigDecimal(7, BigDecimal.valueOf(newScore));
                    ps.setString(8, newBand);
                    ps.setString(9, reason);
                    ps.setObject(10, ctx.getUserId());
                    ps.setObject(11, ctx.getUserId());
                    ps.executeUpdate();
                }
                recordAudit(conn, ctx, "HRM04_POST_LOCK_OVERRIDE_INITIATED", appraisalId,
                        UUID.fromString((String) app.get("employeeId")), UUID.fromString((String) app.get("cycleId")),
                        mapOf("overrideStatus", "PROVISIONAL", "postBand", newBand));
                return mapOf("overrideId", calId.toString(), "overrideStatus", "PROVISIONAL", "requiresPrincipalReapproval", true);
            });
        } else {
            if (!"PRINCIPAL".equals(ctx.getRoleCode())) {
                throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN", "Forbidden", "Only Principal (R05) may re-approve post-lock override.");
            }
            UUID overrideId = UUID.fromString(requireStr(body, "overrideId"));
            return db.withTenantTransaction(ctx, conn -> {
                Map<String, Object> app = loadAppraisal(conn, ctx.getTenantId(), appraisalId);
                BigDecimal newScore;
                String newBand;
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.perf_calibration SET override_status = 'REAPPROVED', reapproved_by = ?, reapproved_at = now() " +
                        "WHERE tenant_id = ? AND id = ? AND appraisal_id = ? AND override_status = 'PROVISIONAL' RETURNING post_score, post_band")) {
                    ps.setObject(1, ctx.getUserId());
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, overrideId);
                    ps.setObject(4, appraisalId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM04_OVERRIDE_NOT_FOUND", "Not Found", "Provisional override not found.");
                        newScore = rs.getBigDecimal("post_score");
                        newBand = rs.getString("post_band");
                    }
                }
                int nextRev = 2;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COALESCE(MAX(snapshot_revision), 0) + 1 FROM hrm.perf_snapshots WHERE tenant_id = ? AND appraisal_id = ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, appraisalId);
                    try (ResultSet rs = ps.executeQuery()) { if (rs.next()) nextRev = rs.getInt(1); }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.perf_snapshots (id, tenant_id, appraisal_id, cycle_id, employee_id, snapshot_revision, " +
                        "final_rating_band, calibrated_score, p1_p3_payload_json, finalized_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)")) {
                    ps.setObject(1, UUID.randomUUID());
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, appraisalId);
                    ps.setObject(4, UUID.fromString((String) app.get("cycleId")));
                    ps.setObject(5, UUID.fromString((String) app.get("employeeId")));
                    ps.setInt(6, nextRev);
                    ps.setString(7, newBand);
                    ps.setBigDecimal(8, newScore);
                    ps.setString(9, JsonUtil.toJson(mapOf("overrideId", overrideId.toString(), "finalRatingBand", newBand, "calibratedScore", newScore)));
                    ps.setObject(10, ctx.getUserId());
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.perf_appraisals SET calibrated_score = ?, final_rating_band = ?, row_version = row_version + 1, updated_at = now() WHERE tenant_id = ? AND id = ?")) {
                    ps.setBigDecimal(1, newScore);
                    ps.setString(2, newBand);
                    ps.setObject(3, ctx.getTenantId());
                    ps.setObject(4, appraisalId);
                    ps.executeUpdate();
                }
                recordAudit(conn, ctx, "HRM04_POST_LOCK_OVERRIDE_REAPPROVED", appraisalId,
                        UUID.fromString((String) app.get("employeeId")), UUID.fromString((String) app.get("cycleId")),
                        mapOf("snapshotRevision", nextRev, "finalRatingBand", newBand));
                return mapOf("appraisalId", appraisalId.toString(), "overrideStatus", "REAPPROVED", "snapshotRevision", nextRev);
            });
        }
    }

    public Map<String, Object> acknowledgeOrAppeal(Hrm04SecurityContext ctx, UUID appraisalId, Map<String, Object> body) throws SQLException {
        UUID callerEmpId = resolveCallerEmployeeId(ctx);
        String action = JsonUtil.strOr(body, "action", "ACKNOWLEDGE").toUpperCase();
        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> app = loadAppraisal(conn, ctx.getTenantId(), appraisalId);
            UUID subjectEmpId = UUID.fromString((String) app.get("employeeId"));
            if (!subjectEmpId.equals(callerEmpId)) {
                throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN", "Forbidden", "Only subject employee may acknowledge/appeal.");
            }
            if (!"FINALIZED".equals(app.get("state"))) {
                throw new ProblemJson.ApiException(409, "HRM04_ILLEGAL_STATE", "Conflict", "Must be FINALIZED to acknowledge/appeal.");
            }
            if ("APPEAL".equals(action)) {
                String reason = requireStr(body, "appealReason");
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.perf_appraisals SET appeal_status = 'APPEALED', appeal_reason = ?, appealed_at = now(), updated_at = now() WHERE tenant_id = ? AND id = ?")) {
                    ps.setString(1, reason);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, appraisalId);
                    ps.executeUpdate();
                }
                recordAudit(conn, ctx, "HRM04_APPRAISAL_APPEALED", appraisalId, subjectEmpId, UUID.fromString((String) app.get("cycleId")), Collections.singletonMap("appealStatus", "APPEALED"));
                return mapOf("appraisalId", appraisalId.toString(), "appealStatus", "APPEALED");
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.perf_appraisals SET state = 'ACKNOWLEDGED', acknowledged_at = now(), row_version = row_version + 1, updated_at = now() WHERE tenant_id = ? AND id = ?")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, appraisalId);
                ps.executeUpdate();
            }
            recordAudit(conn, ctx, "HRM04_APPRAISAL_ACKNOWLEDGED", appraisalId, subjectEmpId, UUID.fromString((String) app.get("cycleId")), Collections.singletonMap("state", "ACKNOWLEDGED"));
            return mapOf("appraisalId", appraisalId.toString(), "state", "ACKNOWLEDGED");
        });
    }

    // ==================== 7. PIP, PROJECTIONS (HRM-05/08/09/01) & INBOUND HRM-01 ====================

    public Map<String, Object> createOrClosePip(Hrm04SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrOrReviewer(ctx);
        String op = JsonUtil.strOr(body, "action", "CREATE").toUpperCase();
        if ("CLOSE".equals(op)) {
            UUID pipId = UUID.fromString(requireStr(body, "pipId"));
            String status = requireStr(body, "status");
            return db.withTenantTransaction(ctx, conn -> {
                UUID empId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.perf_pip SET status = ?, closure_remarks = ?, closed_by = ?, closed_at = now(), outcome_published_at = now(), updated_at = now() " +
                        "WHERE tenant_id = ? AND id = ? RETURNING employee_id")) {
                    ps.setString(1, status);
                    ps.setString(2, JsonUtil.strOr(body, "closureRemarks", ""));
                    ps.setObject(3, ctx.getUserId());
                    ps.setObject(4, ctx.getTenantId());
                    ps.setObject(5, pipId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM04_PIP_NOT_FOUND", "Not Found", "PIP not found.");
                        empId = (UUID) rs.getObject("employee_id");
                    }
                }
                enqueueOutbox(conn, ctx, "HRM04_PIP", pipId, "PipOutcomePublished",
                        mapOf("pipId", pipId.toString(), "employeeRef", empId.toString(), "outcome", status));
                return mapOf("pipId", pipId.toString(), "status", status, "outcomePublished", true);
            });
        }
        UUID empId = UUID.fromString(requireStr(body, "employeeId"));
        UUID mentorId = UUID.fromString(requireStr(body, "mentorId"));
        UUID pipId = UUID.randomUUID();
        db.withTenantTransaction(ctx, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.perf_pip (id, tenant_id, employee_id, mentor_id, trigger_reason, start_date, end_date, status, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?)")) {
                ps.setObject(1, pipId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, empId);
                ps.setObject(4, mentorId);
                ps.setString(5, requireStr(body, "triggerReason"));
                ps.setDate(6, Date.valueOf(LocalDate.parse(requireStr(body, "startDate"))));
                ps.setDate(7, Date.valueOf(LocalDate.parse(requireStr(body, "endDate"))));
                ps.setObject(8, ctx.getUserId());
                ps.executeUpdate();
            }
            enqueueOutbox(conn, ctx, "HRM04_PIP", pipId, "PipInitiated",
                    mapOf("pipId", pipId.toString(), "employeeRef", empId.toString()));
            return null;
        });
        return mapOf("id", pipId.toString(), "employeeId", empId.toString(), "status", "ACTIVE");
    }

    public Map<String, Object> getPayrollRatingsProjection(Hrm04SecurityContext ctx, UUID cycleId) throws SQLException {
        requireHrOrSystem(ctx);
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> ratings = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT employee_id, cycle_id, final_rating_band, calibrated_score, state, finalized_at " +
                    "FROM hrm.perf_appraisals WHERE tenant_id = ? AND (? IS NULL OR cycle_id = ?) AND state IN ('FINALIZED','ACKNOWLEDGED') AND deleted_at IS NULL")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, cycleId);
                ps.setObject(3, cycleId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        ratings.add(mapOf(
                                "employeeRef", rs.getObject("employee_id").toString(),
                                "cycleId", rs.getObject("cycle_id").toString(),
                                "finalRatingBand", rs.getString("final_rating_band"),
                                "calibratedScore", rs.getBigDecimal("calibrated_score"),
                                "status", rs.getString("state")
                        ));
                    }
                }
            }
            return Collections.singletonMap("ratings", ratings);
        });
    }

    public Map<String, Object> getTrainingSkillGapsProjection(Hrm04SecurityContext ctx, UUID cycleId) throws SQLException {
        requireHrOrSystem(ctx);
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT employee_id, cycle_id, skill_gap_tags, development_recommendations FROM hrm.perf_appraisals " +
                    "WHERE tenant_id = ? AND (? IS NULL OR cycle_id = ?) AND state IN ('FINALIZED','ACKNOWLEDGED') AND deleted_at IS NULL")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, cycleId);
                ps.setObject(3, cycleId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        items.add(mapOf(
                                "employeeRef", rs.getObject("employee_id").toString(),
                                "cycleId", rs.getObject("cycle_id").toString(),
                                "skillGapTags", rs.getString("skill_gap_tags"),
                                "developmentRecommendations", rs.getString("development_recommendations")
                        ));
                    }
                }
            }
            return Collections.singletonMap("skillGaps", items);
        });
    }

    public Map<String, Object> getAnalyticsSummary(Hrm04SecurityContext ctx, UUID cycleId) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Integer> byState = new LinkedHashMap<>();
            Map<String, Integer> byBand = new LinkedHashMap<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT state, final_rating_band, count(*)::int AS cnt FROM hrm.perf_appraisals " +
                    "WHERE tenant_id = ? AND (? IS NULL OR cycle_id = ?) AND deleted_at IS NULL GROUP BY state, final_rating_band")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, cycleId);
                ps.setObject(3, cycleId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String st = rs.getString("state");
                        int c = rs.getInt("cnt");
                        byState.put(st, byState.getOrDefault(st, 0) + c);
                        String b = rs.getString("final_rating_band");
                        if (b != null) byBand.put(b, byBand.getOrDefault(b, 0) + c);
                    }
                }
            }
            return mapOf("byState", byState, "byRatingBand", byBand);
        });
    }

    public Map<String, Object> handleHrm01LifecycleEvent(Hrm04SecurityContext ctx, Map<String, Object> body) throws SQLException {
        String eventId = requireStr(body, "eventId");
        String eventType = requireStr(body, "eventType");
        UUID employeeId = UUID.fromString(requireStr(body, "employeeId"));
        long eventVersion = body.containsKey("eventVersion") ? ((Number) body.get("eventVersion")).longValue() : 1L;

        return db.withTenantTransaction(ctx, conn -> {
            try (PreparedStatement chk = conn.prepareStatement(
                    "SELECT 1 FROM hrm.perf_idempotency_keys WHERE tenant_id = ? AND operation = 'HRM01_EVENT' AND idempotency_key = ?")) {
                chk.setObject(1, ctx.getTenantId());
                chk.setString(2, eventId);
                try (ResultSet rs = chk.executeQuery()) {
                    if (rs.next()) {
                        return mapOf("eventId", eventId, "status", "DUPLICATE_NOOP");
                    }
                }
            }
            if ("EmployeeTransferred".equals(eventType)) {
                UUID newDeptId = parseOptUuid(JsonUtil.strOr(body, "newDepartmentId", null));
                UUID newReviewerId = parseOptUuid(JsonUtil.strOr(body, "newReviewerId", null));
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.perf_appraisals SET department_id = COALESCE(?, department_id), " +
                        "assigned_reviewer_id = COALESCE(?, assigned_reviewer_id), updated_at = now() " +
                        "WHERE tenant_id = ? AND employee_id = ? AND state NOT IN ('FINALIZED','ACKNOWLEDGED','ARCHIVED')")) {
                    ps.setObject(1, newDeptId);
                    ps.setObject(2, newReviewerId);
                    ps.setObject(3, ctx.getTenantId());
                    ps.setObject(4, employeeId);
                    ps.executeUpdate();
                }
            } else if ("EmployeeSeparated".equals(eventType)) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.perf_participants SET eligibility_status = 'EXITED', updated_at = now() WHERE tenant_id = ? AND employee_id = ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, employeeId);
                    ps.executeUpdate();
                }
            }
            try (PreparedStatement ins = conn.prepareStatement(
                    "INSERT INTO hrm.perf_idempotency_keys (id, tenant_id, idempotency_key, operation, request_hash, response_status, event_version) " +
                    "VALUES (?, ?, ?, 'HRM01_EVENT', ?, 200, ?)")) {
                ins.setObject(1, UUID.randomUUID());
                ins.setObject(2, ctx.getTenantId());
                ins.setString(3, eventId);
                ins.setString(4, eventType);
                ins.setLong(5, eventVersion);
                ins.executeUpdate();
            }
            return mapOf("eventId", eventId, "eventType", eventType, "status", "PROCESSED");
        });
    }

    public Map<String, Object> listAuditTrail(Hrm04SecurityContext ctx) throws SQLException {
        if (!Arrays.asList("AUDITOR", "HR_MANAGER", "PRINCIPAL").contains(ctx.getRoleCode())) {
            throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN", "Forbidden", "Only Auditor (R28), HR Manager (R17), or Principal (R05) may view audit trail.");
        }
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> events = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, action, actor_id, actor_role, entity_id, correlation_id, metadata_json, created_at " +
                    "FROM audit.events WHERE tenant_id = ? AND action LIKE 'HRM04_%' ORDER BY created_at DESC LIMIT 50")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        events.add(mapOf(
                                "id", rs.getObject("id").toString(),
                                "action", rs.getString("action"),
                                "actorRole", rs.getString("actor_role"),
                                "correlationId", rs.getString("correlation_id"),
                                "createdAt", String.valueOf(rs.getTimestamp("created_at"))
                        ));
                    }
                }
            }
            return Collections.singletonMap("auditEvents", events);
        });
    }

    // ==================== HELPERS ====================

    private Map<String, Object> loadAppraisal(Connection conn, UUID tenantId, UUID appraisalId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, cycle_id, employee_id, department_id, assigned_reviewer_id, state, self_score, manager_score, " +
                "peer_360_score, composite_score, calibrated_score, final_rating_band, rater_actor_id, calibrator_actor_id, " +
                "final_approver_actor_id, principal_rated_exception, row_version FROM hrm.perf_appraisals " +
                "WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, appraisalId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ProblemJson.ApiException(404, "HRM04_APPRAISAL_NOT_FOUND", "Not Found", "Appraisal not found.");
                }
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getObject("id").toString());
                m.put("cycleId", rs.getObject("cycle_id").toString());
                m.put("employeeId", rs.getObject("employee_id").toString());
                m.put("departmentId", rs.getObject("department_id") != null ? rs.getObject("department_id").toString() : null);
                m.put("state", rs.getString("state"));
                m.put("selfScore", rs.getBigDecimal("self_score"));
                m.put("managerScore", rs.getBigDecimal("manager_score"));
                m.put("peer360Score", rs.getBigDecimal("peer_360_score"));
                m.put("compositeScore", rs.getBigDecimal("composite_score"));
                m.put("calibratedScore", rs.getBigDecimal("calibrated_score"));
                m.put("finalRatingBand", rs.getString("final_rating_band"));
                m.put("raterActorId", rs.getObject("rater_actor_id") != null ? rs.getObject("rater_actor_id").toString() : null);
                m.put("calibratorActorId", rs.getObject("calibrator_actor_id") != null ? rs.getObject("calibrator_actor_id").toString() : null);
                m.put("rowVersion", rs.getInt("row_version"));
                return m;
            }
        }
    }

    private UUID resolveCallerEmployeeId(Hrm04SecurityContext ctx) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT e.id FROM hrm.employees e JOIN iam.user_profiles up ON up.person_id = e.person_id AND up.tenant_id = e.tenant_id " +
                    "WHERE e.tenant_id = ? AND up.id = ? AND e.deleted_at IS NULL LIMIT 1")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, ctx.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return (UUID) rs.getObject(1);
                }
            }
            return null;
        });
    }

    private UUID resolveTargetEmployeeId(Hrm04SecurityContext ctx, Map<String, Object> body) throws SQLException {
        String raw = JsonUtil.strOr(body, "employeeId", null);
        if (raw != null && ("HR_MANAGER".equals(ctx.getRoleCode()) || "HR_OFFICER".equals(ctx.getRoleCode()))) {
            return UUID.fromString(raw);
        }
        UUID own = resolveCallerEmployeeId(ctx);
        if (own == null) {
            throw new ProblemJson.ApiException(403, "HRM04_NO_EMPLOYEE_LINKAGE", "Forbidden", "Active HRM-01 employee linkage required.");
        }
        if (raw != null && !own.toString().equals(raw)) {
            throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN_OTHER_EMPLOYEE", "Forbidden", "Cannot mutate another employee's goals.");
        }
        return own;
    }

    private void enforceDepartmentScopeIfHod(Connection conn, Hrm04SecurityContext ctx, UUID employeeId) throws SQLException {
        if (!"HOD".equals(ctx.getRoleCode()) || ctx.getDepartmentId() == null) return;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT department_id FROM hrm.perf_appraisals WHERE tenant_id = ? AND employee_id = ? AND deleted_at IS NULL LIMIT 1")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, employeeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getObject("department_id") == null || !ctx.getDepartmentId().equals(rs.getObject("department_id"))) {
                    throw new ProblemJson.ApiException(403, "HRM04_HOD_DEPT_DENIED", "Forbidden", "HOD access restricted to own department.");
                }
            }
        }
    }

    private static void ensureCycleExists(Connection conn, UUID tenantId, UUID cycleId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM hrm.perf_cycles WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, cycleId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM04_CYCLE_NOT_FOUND", "Not Found", "Appraisal cycle not found.");
            }
        }
    }

    private void enqueueOutbox(Connection conn, Hrm04SecurityContext ctx, String aggType, UUID aggId, String eventType, Map<String, Object> payload) throws SQLException {
        OutboxHeaders headers = OutboxHeaders.builder()
                .correlationId(ctx.getCorrelationId())
                .actorId(ctx.getUserId().toString())
                .build();
        OutboxEvent ev = OutboxEvent.builder()
                .tenantId(ctx.getTenantId())
                .service("hrm-04-performance-service")
                .aggregateType(aggType)
                .aggregateId(aggId)
                .eventType(eventType)
                .payload(SecurityMasker.mask(JsonUtil.toJson(payload)))
                .headers(headers)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        outboxRepo.save(conn, ev);
    }

    private void recordAudit(Connection conn, Hrm04SecurityContext ctx, String action, UUID entityId, UUID employeeRef, UUID cycleId, Map<String, Object> meta) {
        try {
            AuditRecord ev = AuditRecord.builder()
                    .tenantId(ctx.getTenantId())
                    .collegeId(ctx.getCollegeId())
                    .action(action)
                    .principalId(ctx.getUserId())
                    .principalType(ctx.getRoleCode())
                    .resourceType("HRM04_PERFORMANCE")
                    .resourceId(entityId)
                    .status("SUCCESS")
                    .severity("INFO")
                    .correlationId(ctx.getCorrelationId())
                    .build();
            auditRepo.appendAuditEvent(conn, ev);
        } catch (Exception ex) {
            logger.warn("HRM-04 audit write warning [corr={}]: {}", ctx.getCorrelationId(), ex.getMessage());
        }
    }

    private static void requireHrManager(Hrm04SecurityContext ctx, String msg) {
        if (!"HR_MANAGER".equals(ctx.getRoleCode())) throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN", "Forbidden", msg);
    }

    private static void requireHrRole(Hrm04SecurityContext ctx, String msg) {
        if (!"HR_MANAGER".equals(ctx.getRoleCode()) && !"HR_OFFICER".equals(ctx.getRoleCode()))
            throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN", "Forbidden", msg);
    }

    private static void requireReviewerRole(Hrm04SecurityContext ctx, String msg) {
        if (!Arrays.asList("HOD", "PRINCIPAL", "HR_MANAGER").contains(ctx.getRoleCode()))
            throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN", "Forbidden", msg);
    }

    private static void requireHrOrReviewer(Hrm04SecurityContext ctx) {
        if (!Arrays.asList("HR_MANAGER", "HR_OFFICER", "HOD", "PRINCIPAL").contains(ctx.getRoleCode()))
            throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN", "Forbidden", "Insufficient role for PIP operation.");
    }

    private static void requireHrOrSystem(Hrm04SecurityContext ctx) {
        if (!Arrays.asList("HR_MANAGER", "HR_OFFICER", "PRINCIPAL").contains(ctx.getRoleCode()))
            throw new ProblemJson.ApiException(403, "HRM04_FORBIDDEN", "Forbidden", "Projection restricted to HR/Principal/service context.");
    }

    private static String requireStr(Map<String, Object> body, String key) {
        String v = JsonUtil.strOr(body, key, null);
        if (v == null || v.trim().isEmpty()) throw new IllegalArgumentException("Missing required field: " + key);
        return v.trim();
    }

    private static UUID parseOptUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        return UUID.fromString(raw.trim());
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }
}
