package com.campx.hrm.attendance.service;

import com.campx.hrm.attendance.integration.Hrm01Client;
import com.campx.hrm.attendance.integration.Hrm02Client;
import com.campx.hrm.attendance.integration.NotificationAdapter;
import com.campx.hrm.attendance.persistence.Hrm03Database;
import com.campx.hrm.attendance.security.Hrm03SecurityContext;
import com.campx.hrm.attendance.util.JsonUtil;
import com.campx.hrm.attendance.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.context.SecurityMasker;
import com.campx.platform.audit.AuditRecord;
import com.campx.platform.audit.PostgresAuditRepository;
import com.campx.platform.outbox.OutboxEvent;
import com.campx.platform.outbox.OutboxHeaders;
import com.campx.platform.outbox.PostgresOutboxRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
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
import java.util.concurrent.atomic.AtomicLong;

/**
 * Core domain service for HRM-03 Attendance Management Service (US-001 through US-081).
 */
public class Hrm03DomainService {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm03DomainService.class);
    private static final String SERVICE_NAME = "hrm-03-attendance-service";
    private static final Set<String> EVIDENCE_REQUIRED_CATEGORIES = new HashSet<>(Arrays.asList("OFFICIAL_DUTY", "FIELD_DUTY"));

    private final Hrm03Database db;
    private final Hrm01Client hrm01Client;
    private final Hrm02Client hrm02Client;
    private final NotificationAdapter notificationAdapter;
    private final PostgresOutboxRepository outboxRepo = new PostgresOutboxRepository();
    private final PostgresAuditRepository auditRepo = new PostgresAuditRepository();

    private final AtomicLong checkInCounter = new AtomicLong(0);
    private final AtomicLong checkOutCounter = new AtomicLong(0);
    private final AtomicLong duplicatePunchCounter = new AtomicLong(0);
    private final AtomicLong regularizationCounter = new AtomicLong(0);
    private final AtomicLong calculationFailureCounter = new AtomicLong(0);
    private final AtomicLong absenceReconciledCounter = new AtomicLong(0);

    public Hrm03DomainService(Hrm03Database db, Hrm01Client hrm01Client, Hrm02Client hrm02Client,
                              NotificationAdapter notificationAdapter) {
        this.db = db;
        this.hrm01Client = hrm01Client;
        this.hrm02Client = hrm02Client;
        this.notificationAdapter = notificationAdapter;
    }

    public Map<String, Object> getMetricsSnapshot() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("service", SERVICE_NAME);
        m.put("checkInTotal", checkInCounter.get());
        m.put("checkOutTotal", checkOutCounter.get());
        m.put("duplicatePunchesTotal", duplicatePunchCounter.get());
        m.put("regularizationsTotal", regularizationCounter.get());
        m.put("calculationFailuresTotal", calculationFailureCounter.get());
        m.put("absencesReconciledTotal", absenceReconciledCounter.get());
        return m;
    }

    // =========================================================================
    // S1: Schedules, Shifts, Shift Assignments, Policies & Policy Versions
    // =========================================================================

    public Map<String, Object> listSchedules(Hrm03SecurityContext ctx) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, code, name, scope_type, scope_ref_id, working_days::text, weekly_off_days::text, timezone, is_active, row_version " +
                    "FROM hrm.attendance_schedules WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY code ASC")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("id", rs.getString("id"));
                        row.put("code", rs.getString("code"));
                        row.put("name", rs.getString("name"));
                        row.put("scopeType", rs.getString("scope_type"));
                        row.put("scopeRefId", rs.getString("scope_ref_id"));
                        row.put("workingDays", rs.getString("working_days"));
                        row.put("weeklyOffDays", rs.getString("weekly_off_days"));
                        row.put("timezone", rs.getString("timezone"));
                        row.put("isActive", rs.getBoolean("is_active"));
                        row.put("rowVersion", rs.getInt("row_version"));
                        items.add(row);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> createSchedule(Hrm03SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may create work schedules.");
        String code = requireStr(body, "code", "HRM03_SCHEDULE_CODE_REQUIRED");
        String name = requireStr(body, "name", "HRM03_SCHEDULE_NAME_REQUIRED");
        String scopeType = optStr(body, "scopeType", "INSTITUTION");
        UUID scopeRefId = parseOptionalUuid(JsonUtil.str(body, "scopeRefId"));
        String timezone = optStr(body, "timezone", "Asia/Kolkata");
        List<String> workingDays = JsonUtil.stringList(body, "workingDays");
        if (workingDays.isEmpty()) workingDays = Arrays.asList("MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY","SATURDAY");
        List<String> weeklyOffs = JsonUtil.stringList(body, "weeklyOffDays");
        if (weeklyOffs.isEmpty()) weeklyOffs = Collections.singletonList("SUNDAY");

        final String workingJson = JsonUtil.toJson(workingDays);
        final String offJson = JsonUtil.toJson(weeklyOffs);

        return db.withTenantTransaction(ctx, conn -> {
            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.attendance_schedules (id, tenant_id, code, name, scope_type, scope_ref_id, working_days, weekly_off_days, timezone, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                ps.setString(3, code);
                ps.setString(4, name);
                ps.setString(5, scopeType);
                ps.setObject(6, scopeRefId);
                ps.setString(7, workingJson);
                ps.setString(8, offJson);
                ps.setString(9, timezone);
                ps.setObject(10, ctx.getUserId());
                ps.executeUpdate();
            }
            writeHistory(conn, ctx, "SCHEDULE", id, null, "ACTIVE", "CREATE_SCHEDULE", "Schedule " + code);
            writeAudit(conn, ctx, "SCHEDULE_CREATED", "hrm.attendance_schedules", id, "SUCCESS");
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("id", id.toString());
            res.put("code", code);
            res.put("name", name);
            res.put("timezone", timezone);
            return res;
        });
    }

    public Map<String, Object> listShifts(Hrm03SecurityContext ctx) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, code, name, shift_type, start_time, end_time, break_minutes, grace_minutes, expected_working_minutes, is_night_shift, cross_midnight_cutoff_time, is_active, row_version " +
                    "FROM hrm.shifts WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY code ASC")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("id", rs.getString("id"));
                        row.put("code", rs.getString("code"));
                        row.put("name", rs.getString("name"));
                        row.put("shiftType", rs.getString("shift_type"));
                        row.put("startTime", rs.getString("start_time"));
                        row.put("endTime", rs.getString("end_time"));
                        row.put("breakMinutes", rs.getInt("break_minutes"));
                        row.put("graceMinutes", rs.getInt("grace_minutes"));
                        row.put("expectedWorkingMinutes", rs.getInt("expected_working_minutes"));
                        row.put("isNightShift", rs.getBoolean("is_night_shift"));
                        row.put("crossMidnightCutoffTime", rs.getString("cross_midnight_cutoff_time"));
                        row.put("isActive", rs.getBoolean("is_active"));
                        row.put("rowVersion", rs.getInt("row_version"));
                        items.add(row);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> createShift(Hrm03SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may configure shift definitions.");
        String code = requireStr(body, "code", "HRM03_SHIFT_CODE_REQUIRED");
        String name = requireStr(body, "name", "HRM03_SHIFT_NAME_REQUIRED");
        LocalTime start = LocalTime.parse(requireStr(body, "startTime", "HRM03_SHIFT_START_REQUIRED"));
        LocalTime end = LocalTime.parse(requireStr(body, "endTime", "HRM03_SHIFT_END_REQUIRED"));
        String shiftType = optStr(body, "shiftType", "GENERAL");
        int breakMins = optInt(body, "breakMinutes", 60);
        int graceMins = optInt(body, "graceMinutes", 15);
        int expectedMins = optInt(body, "expectedWorkingMinutes", 480);
        boolean night = Boolean.TRUE.equals(JsonUtil.bool(body, "isNightShift")) || end.isBefore(start);
        String cutoffRaw = JsonUtil.str(body, "crossMidnightCutoffTime");
        LocalTime cutoff = (cutoffRaw != null && !cutoffRaw.isEmpty()) ? LocalTime.parse(cutoffRaw) : (night ? LocalTime.of(12, 0) : null);

        return db.withTenantTransaction(ctx, conn -> {
            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.shifts (id, tenant_id, code, name, shift_type, start_time, end_time, break_minutes, grace_minutes, expected_working_minutes, is_night_shift, cross_midnight_cutoff_time, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                ps.setString(3, code);
                ps.setString(4, name);
                ps.setString(5, shiftType);
                ps.setTime(6, Time.valueOf(start));
                ps.setTime(7, Time.valueOf(end));
                ps.setInt(8, breakMins);
                ps.setInt(9, graceMins);
                ps.setInt(10, expectedMins);
                ps.setBoolean(11, night);
                ps.setTime(12, cutoff != null ? Time.valueOf(cutoff) : null);
                ps.setObject(13, ctx.getUserId());
                ps.executeUpdate();
            }
            writeAudit(conn, ctx, "SHIFT_CREATED", "hrm.shifts", id, "SUCCESS");
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("id", id.toString());
            res.put("code", code);
            res.put("name", name);
            res.put("isNightShift", night);
            return res;
        });
    }

    public Map<String, Object> listShiftAssignments(Hrm03SecurityContext ctx, UUID employeeIdFilter) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            UUID selfEmpId = resolveOwnEmployeeId(conn, ctx.getTenantId(), ctx.getUserId());
            UUID targetEmp = employeeIdFilter;
            if (!ctx.isHrOperator() && !ctx.isPrincipal() && !ctx.isCollegeAdmin() && !ctx.isHod()) {
                targetEmp = selfEmpId;
                if (targetEmp == null) return wrapItems(Collections.emptyList());
            }
            List<Map<String, Object>> items = new ArrayList<>();
            StringBuilder sql = new StringBuilder(
                    "SELECT sa.id, sa.employee_id, sa.shift_id, s.code AS shift_code, s.name AS shift_name, sa.schedule_id, sa.valid_from, sa.valid_to, sa.is_primary, sa.row_version " +
                    "FROM hrm.shift_assignments sa JOIN hrm.shifts s ON s.id = sa.shift_id " +
                    "WHERE sa.tenant_id = ? AND sa.deleted_at IS NULL ");
            if (targetEmp != null) sql.append("AND sa.employee_id = ? ");
            sql.append("ORDER BY sa.valid_from DESC");
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                ps.setObject(1, ctx.getTenantId());
                if (targetEmp != null) ps.setObject(2, targetEmp);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("id", rs.getString("id"));
                        row.put("employeeId", rs.getString("employee_id"));
                        row.put("shiftId", rs.getString("shift_id"));
                        row.put("shiftCode", rs.getString("shift_code"));
                        row.put("shiftName", rs.getString("shift_name"));
                        row.put("scheduleId", rs.getString("schedule_id"));
                        row.put("validFrom", rs.getString("valid_from"));
                        row.put("validTo", rs.getString("valid_to"));
                        row.put("isPrimary", rs.getBoolean("is_primary"));
                        row.put("rowVersion", rs.getInt("row_version"));
                        items.add(row);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> createShiftAssignment(Hrm03SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrOperator(ctx, "Only HR Manager (R17) or HR Officer (R18) may assign employee shifts.");
        UUID employeeId = parseUuid(requireStr(body, "employeeId", "HRM03_EMPLOYEE_REQUIRED"), "employeeId");
        UUID shiftId = parseUuid(requireStr(body, "shiftId", "HRM03_SHIFT_REQUIRED"), "shiftId");
        UUID scheduleId = parseOptionalUuid(JsonUtil.str(body, "scheduleId"));
        LocalDate validFrom = LocalDate.parse(requireStr(body, "validFrom", "HRM03_VALID_FROM_REQUIRED"));
        String validToRaw = JsonUtil.str(body, "validTo");
        LocalDate validTo = (validToRaw != null && !validToRaw.isEmpty()) ? LocalDate.parse(validToRaw) : null;
        if (validTo != null && validTo.isBefore(validFrom)) {
            throw new ProblemJson.ApiException(422, "HRM03_INVALID_DATE_RANGE", "Unprocessable Entity", "validTo must be >= validFrom");
        }

        verifyActiveEmployee(ctx, employeeId);

        return db.withTenantTransaction(ctx, conn -> {
            // Overlap guard (US-022)
            try (PreparedStatement chk = conn.prepareStatement(
                    "SELECT 1 FROM hrm.shift_assignments WHERE tenant_id = ? AND employee_id = ? AND is_primary = true AND deleted_at IS NULL " +
                    "AND valid_from <= COALESCE(?, '9999-12-31'::date) AND COALESCE(valid_to, '9999-12-31'::date) >= ? LIMIT 1")) {
                chk.setObject(1, ctx.getTenantId());
                chk.setObject(2, employeeId);
                chk.setDate(3, validTo != null ? Date.valueOf(validTo) : null);
                chk.setDate(4, Date.valueOf(validFrom));
                try (ResultSet rs = chk.executeQuery()) {
                    if (rs.next()) {
                        throw new ProblemJson.ApiException(409, "HRM03_SHIFT_ASSIGNMENT_OVERLAP", "Conflict",
                                "Overlapping primary shift assignment exists for employee on the requested dates.");
                    }
                }
            }

            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.shift_assignments (id, tenant_id, employee_id, shift_id, schedule_id, valid_from, valid_to, is_primary, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, true, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, employeeId);
                ps.setObject(4, shiftId);
                ps.setObject(5, scheduleId);
                ps.setDate(6, Date.valueOf(validFrom));
                ps.setDate(7, validTo != null ? Date.valueOf(validTo) : null);
                ps.setObject(8, ctx.getUserId());
                ps.executeUpdate();
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("assignmentId", id.toString());
            payload.put("employeeId", employeeId.toString());
            payload.put("shiftId", shiftId.toString());
            payload.put("validFrom", validFrom.toString());
            persistOutbox(conn, ctx, "SHIFT_ASSIGNMENT", id, "ShiftAssigned", payload);
            writeAudit(conn, ctx, "SHIFT_ASSIGNED", "hrm.shift_assignments", id, "SUCCESS");

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("id", id.toString());
            res.put("employeeId", employeeId.toString());
            res.put("shiftId", shiftId.toString());
            res.put("validFrom", validFrom.toString());
            return res;
        });
    }

    public Map<String, Object> listPolicies(Hrm03SecurityContext ctx) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT p.id, p.name, p.scope_type, p.scope_ref_id, p.priority, p.current_version_id, p.backdate_window_days, p.is_active, " +
                    "pv.version_number, pv.grace_minutes, pv.late_after_minutes, pv.early_departure_minutes, pv.half_day_minutes, pv.full_day_minutes, pv.overtime_eligible, pv.overtime_after_minutes " +
                    "FROM hrm.attendance_policies p LEFT JOIN hrm.attendance_policy_versions pv ON pv.id = p.current_version_id " +
                    "WHERE p.tenant_id = ? AND p.deleted_at IS NULL ORDER BY p.priority ASC, p.name ASC")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("id", rs.getString("id"));
                        row.put("name", rs.getString("name"));
                        row.put("scopeType", rs.getString("scope_type"));
                        row.put("scopeRefId", rs.getString("scope_ref_id"));
                        row.put("priority", rs.getInt("priority"));
                        row.put("currentVersionId", rs.getString("current_version_id"));
                        row.put("versionNumber", rs.getObject("version_number"));
                        row.put("graceMinutes", rs.getObject("grace_minutes"));
                        row.put("lateAfterMinutes", rs.getObject("late_after_minutes"));
                        row.put("earlyDepartureMinutes", rs.getObject("early_departure_minutes"));
                        row.put("halfDayMinutes", rs.getObject("half_day_minutes"));
                        row.put("fullDayMinutes", rs.getObject("full_day_minutes"));
                        row.put("overtimeEligible", rs.getObject("overtime_eligible"));
                        row.put("backdateWindowDays", rs.getInt("backdate_window_days"));
                        row.put("isActive", rs.getBoolean("is_active"));
                        items.add(row);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> createPolicy(Hrm03SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may create attendance policies.");
        String name = requireStr(body, "name", "HRM03_POLICY_NAME_REQUIRED");
        String scopeType = optStr(body, "scopeType", "INSTITUTION");
        UUID scopeRefId = parseOptionalUuid(JsonUtil.str(body, "scopeRefId"));
        int priority = AttendanceCalculationEngine.scopePrecedenceRank(scopeType);
        int graceMins = optInt(body, "graceMinutes", 15);
        int lateAfter = optInt(body, "lateAfterMinutes", 15);
        int earlyMins = optInt(body, "earlyDepartureMinutes", 15);
        int minWork = optInt(body, "minWorkingMinutes", 240);
        int halfDay = optInt(body, "halfDayMinutes", 240);
        int fullDay = optInt(body, "fullDayMinutes", 480);
        boolean otEligible = Boolean.TRUE.equals(JsonUtil.bool(body, "overtimeEligible"));
        int otAfter = optInt(body, "overtimeAfterMinutes", 480);
        int backdateDays = optInt(body, "backdateWindowDays", 7);
        LocalDate effectiveFrom = LocalDate.parse(optStr(body, "effectiveFrom", LocalDate.now().toString()));

        return db.withTenantTransaction(ctx, conn -> {
            UUID policyId = UUID.randomUUID();
            UUID versionId = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.attendance_policies (id, tenant_id, name, scope_type, scope_ref_id, priority, current_version_id, late_after_minutes, half_day_hours, full_day_hours, overtime_after_hours, effective_from, backdate_window_days, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, policyId);
                ps.setObject(2, ctx.getTenantId());
                ps.setString(3, name);
                ps.setString(4, scopeType);
                ps.setObject(5, scopeRefId);
                ps.setInt(6, priority);
                ps.setObject(7, versionId);
                ps.setInt(8, lateAfter);
                ps.setBigDecimal(9, java.math.BigDecimal.valueOf(halfDay / 60.0));
                ps.setBigDecimal(10, java.math.BigDecimal.valueOf(fullDay / 60.0));
                ps.setBigDecimal(11, java.math.BigDecimal.valueOf(otAfter / 60.0));
                ps.setDate(12, Date.valueOf(effectiveFrom));
                ps.setInt(13, backdateDays);
                ps.setObject(14, ctx.getUserId());
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.attendance_policy_versions (id, tenant_id, policy_id, version_number, rules_snapshot, grace_minutes, late_after_minutes, early_departure_minutes, min_working_minutes, half_day_minutes, full_day_minutes, overtime_eligible, overtime_after_minutes, backdate_window_days, effective_from, published_by) " +
                    "VALUES (?, ?, ?, 1, ?::jsonb, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, versionId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, policyId);
                ps.setString(4, JsonUtil.toJson(body));
                ps.setInt(5, graceMins);
                ps.setInt(6, lateAfter);
                ps.setInt(7, earlyMins);
                ps.setInt(8, minWork);
                ps.setInt(9, halfDay);
                ps.setInt(10, fullDay);
                ps.setBoolean(11, otEligible);
                ps.setInt(12, otAfter);
                ps.setInt(13, backdateDays);
                ps.setDate(14, Date.valueOf(effectiveFrom));
                ps.setObject(15, ctx.getUserId());
                ps.executeUpdate();
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("policyId", policyId.toString());
            payload.put("policyVersionId", versionId.toString());
            payload.put("versionNumber", 1);
            persistOutbox(conn, ctx, "ATTENDANCE_POLICY", policyId, "AttendancePolicyActivated", payload);
            writeAudit(conn, ctx, "POLICY_CREATED", "hrm.attendance_policies", policyId, "SUCCESS");

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("id", policyId.toString());
            res.put("currentVersionId", versionId.toString());
            res.put("versionNumber", 1);
            res.put("name", name);
            return res;
        });
    }

    public Map<String, Object> publishPolicyVersion(Hrm03SecurityContext ctx, UUID policyId, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may publish new attendance policy versions.");
        return db.withTenantTransaction(ctx, conn -> {
            int nextVer = 1;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COALESCE(MAX(version_number), 0) + 1 FROM hrm.attendance_policy_versions WHERE tenant_id = ? AND policy_id = ?")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, policyId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) nextVer = rs.getInt(1);
                }
            }
            UUID versionId = UUID.randomUUID();
            int graceMins = optInt(body, "graceMinutes", 15);
            int lateAfter = optInt(body, "lateAfterMinutes", 15);
            int earlyMins = optInt(body, "earlyDepartureMinutes", 15);
            int minWork = optInt(body, "minWorkingMinutes", 240);
            int halfDay = optInt(body, "halfDayMinutes", 240);
            int fullDay = optInt(body, "fullDayMinutes", 480);
            boolean otEligible = Boolean.TRUE.equals(JsonUtil.bool(body, "overtimeEligible"));
            int otAfter = optInt(body, "overtimeAfterMinutes", 480);
            int backdateDays = optInt(body, "backdateWindowDays", 7);
            LocalDate effectiveFrom = LocalDate.parse(optStr(body, "effectiveFrom", LocalDate.now().toString()));

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.attendance_policy_versions (id, tenant_id, policy_id, version_number, rules_snapshot, grace_minutes, late_after_minutes, early_departure_minutes, min_working_minutes, half_day_minutes, full_day_minutes, overtime_eligible, overtime_after_minutes, backdate_window_days, effective_from, published_by) " +
                    "VALUES (?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, versionId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, policyId);
                ps.setInt(4, nextVer);
                ps.setString(5, JsonUtil.toJson(body));
                ps.setInt(6, graceMins);
                ps.setInt(7, lateAfter);
                ps.setInt(8, earlyMins);
                ps.setInt(9, minWork);
                ps.setInt(10, halfDay);
                ps.setInt(11, fullDay);
                ps.setBoolean(12, otEligible);
                ps.setInt(13, otAfter);
                ps.setInt(14, backdateDays);
                ps.setDate(15, Date.valueOf(effectiveFrom));
                ps.setObject(16, ctx.getUserId());
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.attendance_policies SET current_version_id = ?, backdate_window_days = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                ps.setObject(1, versionId);
                ps.setInt(2, backdateDays);
                ps.setObject(3, ctx.getUserId());
                ps.setObject(4, ctx.getTenantId());
                ps.setObject(5, policyId);
                ps.executeUpdate();
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("policyId", policyId.toString());
            payload.put("policyVersionId", versionId.toString());
            payload.put("versionNumber", nextVer);
            persistOutbox(conn, ctx, "ATTENDANCE_POLICY", policyId, "AttendancePolicyChanged", payload);

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("policyId", policyId.toString());
            res.put("versionId", versionId.toString());
            res.put("versionNumber", nextVer);
            return res;
        });
    }

    // =========================================================================
    // S1: Daily Record Generator, Check-In, Check-Out & Raw Punches
    // =========================================================================

    public Map<String, Object> generateDailyRecords(Hrm03SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrOperator(ctx, "Only HR Manager (R17) or HR Officer (R18) may run the Daily Record Generator.");
        LocalDate targetDate = LocalDate.parse(optStr(body, "attendanceDate", LocalDate.now().toString()));
        Set<LocalDate> holidays = hrm02Client.fetchHolidayDates(ctx, targetDate.getYear());
        boolean isHoliday = holidays.contains(targetDate);
        boolean isSundayOff = targetDate.getDayOfWeek() == DayOfWeek.SUNDAY;

        return db.withTenantTransaction(ctx, conn -> {
            int created = 0;
            int skipped = 0;
            List<UUID> employees = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id FROM hrm.employees WHERE tenant_id = ? AND deleted_at IS NULL AND status IN ('ACTIVE','PROBATION')")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) employees.add((UUID) rs.getObject(1));
                }
            }
            for (UUID empId : employees) {
                String status = isHoliday ? "HOLIDAY" : (isSundayOff ? "WEEKLY_OFF" : "SCHEDULED");
                UUID dayId = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.attendance_days (id, tenant_id, employee_id, attendance_date, status, lifecycle_state, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, 'SCHEDULED', ?) " +
                        "ON CONFLICT (tenant_id, employee_id, attendance_date) WHERE deleted_at IS NULL DO NOTHING")) {
                    ps.setObject(1, dayId);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, empId);
                    ps.setDate(4, Date.valueOf(targetDate));
                    ps.setString(5, status);
                    ps.setObject(6, ctx.getUserId());
                    int inserted = ps.executeUpdate();
                    if (inserted > 0) {
                        created++;
                        Map<String, Object> p = new LinkedHashMap<>();
                        p.put("attendanceDayId", dayId.toString());
                        p.put("employeeId", empId.toString());
                        p.put("attendanceDate", targetDate.toString());
                        persistOutbox(conn, ctx, "ATTENDANCE_DAY", dayId, "AttendanceCreated", p);
                    } else {
                        skipped++;
                    }
                }
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("attendanceDate", targetDate.toString());
            out.put("createdCount", created);
            out.put("skippedExistingCount", skipped);
            return out;
        });
    }

    public Map<String, Object> recordPunch(Hrm03SecurityContext ctx, String punchType, Map<String, Object> body, String idempotencyKey) throws SQLException {
        UUID bodyEmployeeId = parseOptionalUuid(JsonUtil.str(body, "employeeId"));
        String source = optStr(body, "source", "WEB");
        String workMode = optStr(body, "workMode", "ONSITE");
        String siteId = JsonUtil.str(body, "siteId");
        String deviceId = JsonUtil.str(body, "deviceId");
        String tsRaw = JsonUtil.str(body, "punchedAt");
        Instant punchedAt = (tsRaw != null && !tsRaw.isEmpty()) ? Instant.parse(tsRaw) : Instant.now();

        return db.withTenantTransaction(ctx, conn -> {
            UUID ownEmpId = resolveOwnEmployeeId(conn, ctx.getTenantId(), ctx.getUserId());
            UUID targetEmpId;
            if (bodyEmployeeId != null && !bodyEmployeeId.equals(ownEmpId)) {
                if (!ctx.isHrOperator() && !ctx.isApiClient()) {
                    throw new ProblemJson.ApiException(403, "HRM03_SELF_SERVICE_ONLY", "Forbidden",
                            "Self-service punch cannot target another employee.");
                }
                targetEmpId = bodyEmployeeId;
            } else {
                targetEmpId = ownEmpId != null ? ownEmpId : bodyEmployeeId;
            }
            if (targetEmpId == null) {
                throw new ProblemJson.ApiException(403, "HRM03_EMPLOYEE_LINK_MISSING", "Forbidden",
                        "No active HRM-01 employee linkage found for actor.");
            }

            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                Map<String, Object> cached = findIdempotentResponse(conn, ctx.getTenantId(), idempotencyKey, "POST", "/punches:" + punchType);
                if (cached != null) {
                    duplicatePunchCounter.incrementAndGet();
                    return cached;
                }
            }

            // Verify employee active status via HRM-01 or fail safely (US-047)
            verifyActiveEmployee(ctx, targetEmpId);

            // Resolve shift, schedule, policy & timezone
            ShiftPolicyContext sp = resolveShiftAndPolicy(conn, ctx.getTenantId(), targetEmpId, LocalDate.now(ZoneId.of("Asia/Kolkata")));
            LocalDate attendanceDate = AttendanceCalculationEngine.resolveAttendanceDate(
                    punchedAt, sp.zone, sp.isNightShift, sp.shiftStart, sp.cutoffTime);

            String fingerprint = sha256(targetEmpId + "|" + punchType + "|" + punchedAt.truncatedTo(ChronoUnit.MINUTES));
            // Duplicate punch fingerprint guard (US-030)
            try (PreparedStatement dup = conn.prepareStatement(
                    "SELECT id FROM hrm.attendance_punches WHERE tenant_id = ? AND employee_id = ? AND fingerprint_hash = ? AND punched_at >= ? AND punched_at <= ? LIMIT 1")) {
                dup.setObject(1, ctx.getTenantId());
                dup.setObject(2, targetEmpId);
                dup.setString(3, fingerprint);
                dup.setTimestamp(4, Timestamp.from(punchedAt.minus(60, ChronoUnit.SECONDS)));
                dup.setTimestamp(5, Timestamp.from(punchedAt.plus(60, ChronoUnit.SECONDS)));
                try (ResultSet rs = dup.executeQuery()) {
                    if (rs.next()) {
                        duplicatePunchCounter.incrementAndGet();
                        Map<String, Object> dupRes = new LinkedHashMap<>();
                        dupRes.put("punchId", rs.getString("id"));
                        dupRes.put("duplicateDetected", true);
                        dupRes.put("employeeId", targetEmpId.toString());
                        dupRes.put("attendanceDate", attendanceDate.toString());
                        return dupRes;
                    }
                }
            }

            // Load or create daily attendance record
            DailyRecordRow dayRow = loadOrCreateDailyRecord(conn, ctx, targetEmpId, attendanceDate, sp);
            if ("FINALIZED".equals(dayRow.lifecycleState) || "PROCESSED".equals(dayRow.lifecycleState)) {
                throw new ProblemJson.ApiException(409, "HRM03_DAY_FINALIZED", "Conflict",
                        "Attendance day " + attendanceDate + " is already " + dayRow.lifecycleState + ".");
            }

            if ("OUT".equals(punchType)) {
                if (dayRow.firstIn == null) {
                    throw new ProblemJson.ApiException(409, "HRM03_ORPHAN_CHECKOUT", "Conflict",
                            "Cannot check out without an open check-in.");
                }
                if (punchedAt.isBefore(dayRow.firstIn)) {
                    throw new ProblemJson.ApiException(409, "HRM03_INVALID_PUNCH_SEQUENCE", "Conflict",
                            "Check-out timestamp cannot precede check-in timestamp.");
                }
            }

            UUID punchId = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.attendance_punches (id, tenant_id, employee_id, attendance_day_id, punched_at, punch_type, source, device_id, site_id, work_mode, idempotency_key, fingerprint_hash, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, punchId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, targetEmpId);
                ps.setObject(4, dayRow.id);
                ps.setTimestamp(5, Timestamp.from(punchedAt));
                ps.setString(6, punchType);
                ps.setString(7, source);
                ps.setString(8, deviceId);
                ps.setString(9, siteId);
                ps.setString(10, workMode);
                ps.setString(11, idempotencyKey);
                ps.setString(12, fingerprint);
                ps.setObject(13, ctx.getUserId());
                ps.executeUpdate();
            }

            boolean leaveConflict = "ON_LEAVE".equals(dayRow.status) || dayRow.leaveApplicationId != null;
            String nextLifecycle = "IN".equals(punchType) ? "CHECKED_IN" : "CHECKED_OUT";
            AttendanceCalculationEngine.assertDailyTransition(dayRow.lifecycleState, nextLifecycle);

            Instant newFirstIn = dayRow.firstIn == null || punchedAt.isBefore(dayRow.firstIn)
                    ? ("IN".equals(punchType) ? punchedAt : dayRow.firstIn) : dayRow.firstIn;
            Instant newLastOut = "OUT".equals(punchType) && (dayRow.lastOut == null || punchedAt.isAfter(dayRow.lastOut))
                    ? punchedAt : dayRow.lastOut;

            List<AttendanceCalculationEngine.PunchPair> pairs = loadPunchPairs(conn, ctx.getTenantId(), dayRow.id);
            Set<LocalDate> holidays = hrm02Client.fetchHolidayDates(ctx, attendanceDate.getYear());
            boolean isHoliday = holidays.contains(attendanceDate);
            boolean isWeeklyOff = attendanceDate.getDayOfWeek() == DayOfWeek.SUNDAY;

            AttendanceCalculationEngine.CalculationResult calc = AttendanceCalculationEngine.calculate(
                    attendanceDate, sp.zone, sp.shiftStart, sp.shiftEnd, sp.isNightShift,
                    sp.breakMinutes, sp.graceMinutes, sp.lateAfterMinutes, sp.earlyDepartureMinutes,
                    sp.halfDayMinutes, sp.fullDayMinutes, sp.overtimeEligible, sp.overtimeAfterMinutes,
                    isHoliday, isWeeklyOff, leaveConflict, null, dayRow.isRegularized, pairs);

            String finalLifecycle = "OUT".equals(punchType) ? "CALCULATED" : "CHECKED_IN";
            try (PreparedStatement upd = conn.prepareStatement(
                    "UPDATE hrm.attendance_days SET first_in = ?, last_out = ?, worked_minutes = ?, overtime_minutes = ?, " +
                    "status = ?, lifecycle_state = ?, is_late = ?, is_early_departure = ?, is_overtime = ?, " +
                    "late_minutes = ?, early_departure_minutes = ?, leave_attendance_conflict = ?, " +
                    "policy_version_id = ?, shift_id = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND id = ? AND row_version = ?")) {
                upd.setTimestamp(1, newFirstIn != null ? Timestamp.from(newFirstIn) : null);
                upd.setTimestamp(2, newLastOut != null ? Timestamp.from(newLastOut) : null);
                upd.setInt(3, calc.workedMinutes);
                upd.setInt(4, calc.overtimeMinutes);
                upd.setString(5, calc.primaryStatus);
                upd.setString(6, finalLifecycle);
                upd.setBoolean(7, calc.conditionFlags.contains("LATE"));
                upd.setBoolean(8, calc.conditionFlags.contains("EARLY_DEPARTURE"));
                upd.setBoolean(9, calc.conditionFlags.contains("OVERTIME"));
                upd.setInt(10, calc.lateMinutes);
                upd.setInt(11, calc.earlyDepartureMinutes);
                upd.setBoolean(12, leaveConflict);
                upd.setObject(13, sp.policyVersionId);
                upd.setObject(14, sp.shiftId);
                upd.setObject(15, ctx.getUserId());
                upd.setObject(16, ctx.getTenantId());
                upd.setObject(17, dayRow.id);
                upd.setInt(18, dayRow.rowVersion);
                if (upd.executeUpdate() == 0) {
                    throw new ProblemJson.ApiException(409, "HRM03_CONCURRENT_MODIFICATION", "Conflict",
                            "Attendance record was modified concurrently.");
                }
            }

            if (sp.policyVersionId != null) {
                try (PreparedStatement cps = conn.prepareStatement(
                        "INSERT INTO hrm.attendance_calculations (id, tenant_id, attendance_day_id, employee_id, attendance_date, policy_version_id, shift_id, actual_first_in, actual_last_out, worked_minutes, break_deducted_minutes, late_minutes, early_departure_minutes, overtime_minutes, derived_status, condition_flags) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)")) {
                    cps.setObject(1, UUID.randomUUID());
                    cps.setObject(2, ctx.getTenantId());
                    cps.setObject(3, dayRow.id);
                    cps.setObject(4, targetEmpId);
                    cps.setDate(5, Date.valueOf(attendanceDate));
                    cps.setObject(6, sp.policyVersionId);
                    cps.setObject(7, sp.shiftId);
                    cps.setTimestamp(8, newFirstIn != null ? Timestamp.from(newFirstIn) : null);
                    cps.setTimestamp(9, newLastOut != null ? Timestamp.from(newLastOut) : null);
                    cps.setInt(10, calc.workedMinutes);
                    cps.setInt(11, calc.breakDeductedMinutes);
                    cps.setInt(12, calc.lateMinutes);
                    cps.setInt(13, calc.earlyDepartureMinutes);
                    cps.setInt(14, calc.overtimeMinutes);
                    cps.setString(15, calc.primaryStatus);
                    cps.setString(16, JsonUtil.toJson(calc.conditionFlags));
                    cps.executeUpdate();
                }
            }

            if ("IN".equals(punchType)) checkInCounter.incrementAndGet();
            else checkOutCounter.incrementAndGet();

            Map<String, Object> evPayload = new LinkedHashMap<>();
            evPayload.put("punchId", punchId.toString());
            evPayload.put("attendanceDayId", dayRow.id.toString());
            evPayload.put("employeeId", targetEmpId.toString());
            evPayload.put("attendanceDate", attendanceDate.toString());
            evPayload.put("status", calc.primaryStatus);
            persistOutbox(conn, ctx, "ATTENDANCE_DAY", dayRow.id, "IN".equals(punchType) ? "AttendanceCheckedIn" : "AttendanceCheckedOut", evPayload);
            if ("OUT".equals(punchType)) {
                persistOutbox(conn, ctx, "ATTENDANCE_DAY", dayRow.id, "AttendanceCalculated", evPayload);
            }
            writeHistory(conn, ctx, "ATTENDANCE_DAY", dayRow.id, dayRow.lifecycleState, finalLifecycle, "PUNCH_" + punchType, "Status=" + calc.primaryStatus);
            writeAudit(conn, ctx, "PUNCH_" + punchType, "hrm.attendance_punches", punchId, "SUCCESS");

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("punchId", punchId.toString());
            res.put("attendanceDayId", dayRow.id.toString());
            res.put("employeeId", targetEmpId.toString());
            res.put("attendanceDate", attendanceDate.toString());
            res.put("punchType", punchType);
            res.put("status", calc.primaryStatus);
            res.put("lifecycleState", finalLifecycle);
            res.put("workedMinutes", calc.workedMinutes);
            res.put("lateMinutes", calc.lateMinutes);
            res.put("overtimeMinutes", calc.overtimeMinutes);
            res.put("conditionFlags", calc.conditionFlags);
            res.put("leaveAttendanceConflict", leaveConflict);
            res.put("rowVersion", dayRow.rowVersion + 1);

            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                saveIdempotentResponse(conn, ctx, idempotencyKey, "POST", "/punches:" + punchType, 201, res);
            }
            return res;
        });
    }

    public Map<String, Object> listAttendanceRecords(Hrm03SecurityContext ctx, LocalDate fromDate, LocalDate toDate, UUID employeeIdFilter) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            UUID selfEmpId = resolveOwnEmployeeId(conn, ctx.getTenantId(), ctx.getUserId());
            UUID effectiveEmp = employeeIdFilter;
            if (!ctx.isHrOperator() && !ctx.isPrincipal() && !ctx.isCollegeAdmin() && !ctx.isHod() && !ctx.isAuditor()) {
                effectiveEmp = selfEmpId;
                if (effectiveEmp == null) return wrapItems(Collections.emptyList());
            }
            List<Map<String, Object>> items = new ArrayList<>();
            StringBuilder sql = new StringBuilder(
                    "SELECT ad.id, ad.employee_id, e.employee_no, ad.attendance_date, ad.status, ad.lifecycle_state, " +
                    "ad.first_in, ad.last_out, ad.worked_minutes, ad.overtime_minutes, ad.is_late, ad.is_early_departure, " +
                    "ad.is_overtime, ad.is_regularized, ad.late_minutes, ad.early_departure_minutes, ad.leave_attendance_conflict, " +
                    "ad.reconciliation_status, ad.policy_version_id, ad.row_version " +
                    "FROM hrm.attendance_days ad JOIN hrm.employees e ON e.id = ad.employee_id " +
                    "WHERE ad.tenant_id = ? AND ad.deleted_at IS NULL ");
            if (effectiveEmp != null) sql.append("AND ad.employee_id = ? ");
            if (fromDate != null) sql.append("AND ad.attendance_date >= ? ");
            if (toDate != null) sql.append("AND ad.attendance_date <= ? ");
            sql.append("ORDER BY ad.attendance_date DESC LIMIT 200");

            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                int idx = 1;
                ps.setObject(idx++, ctx.getTenantId());
                if (effectiveEmp != null) ps.setObject(idx++, effectiveEmp);
                if (fromDate != null) ps.setDate(idx++, Date.valueOf(fromDate));
                if (toDate != null) ps.setDate(idx++, Date.valueOf(toDate));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("id", rs.getString("id"));
                        row.put("employeeId", rs.getString("employee_id"));
                        row.put("employeeNo", rs.getString("employee_no"));
                        row.put("attendanceDate", rs.getString("attendance_date"));
                        row.put("status", rs.getString("status"));
                        row.put("lifecycleState", rs.getString("lifecycle_state"));
                        row.put("firstIn", rs.getString("first_in"));
                        row.put("lastOut", rs.getString("last_out"));
                        row.put("workedMinutes", rs.getObject("worked_minutes"));
                        row.put("overtimeMinutes", rs.getObject("overtime_minutes"));
                        row.put("isLate", rs.getBoolean("is_late"));
                        row.put("isEarlyDeparture", rs.getBoolean("is_early_departure"));
                        row.put("isOvertime", rs.getBoolean("is_overtime"));
                        row.put("isRegularized", rs.getBoolean("is_regularized"));
                        row.put("lateMinutes", rs.getInt("late_minutes"));
                        row.put("earlyDepartureMinutes", rs.getInt("early_departure_minutes"));
                        row.put("leaveAttendanceConflict", rs.getBoolean("leave_attendance_conflict"));
                        row.put("reconciliationStatus", rs.getString("reconciliation_status"));
                        row.put("policyVersionId", rs.getString("policy_version_id"));
                        row.put("rowVersion", rs.getInt("row_version"));
                        items.add(row);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> listPunches(Hrm03SecurityContext ctx, UUID employeeIdFilter) throws SQLException {
        // HRM03-OPEN-20 / US-016: Auditor (R28) has zero direct raw punch reads
        if (ctx.isAuditor()) {
            throw new ProblemJson.ApiException(403, "HRM03_AUDITOR_RAW_PUNCH_DENIED", "Forbidden",
                    "Auditor (R28) must inspect attendance audit trails exclusively through Shared Audit.");
        }
        return db.withTenantTransaction(ctx, conn -> {
            UUID selfEmpId = resolveOwnEmployeeId(conn, ctx.getTenantId(), ctx.getUserId());
            UUID effectiveEmp = employeeIdFilter;
            if (!ctx.isHrOperator() && !ctx.isHod()) {
                effectiveEmp = selfEmpId;
                if (effectiveEmp == null) return wrapItems(Collections.emptyList());
            }
            List<Map<String, Object>> items = new ArrayList<>();
            StringBuilder sql = new StringBuilder(
                    "SELECT id, employee_id, attendance_day_id, punched_at, punch_type, source, work_mode " +
                    "FROM hrm.attendance_punches WHERE tenant_id = ? ");
            if (effectiveEmp != null) sql.append("AND employee_id = ? ");
            sql.append("ORDER BY punched_at DESC LIMIT 200");
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                int idx = 1;
                ps.setObject(idx++, ctx.getTenantId());
                if (effectiveEmp != null) ps.setObject(idx++, effectiveEmp);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("id", rs.getString("id"));
                        row.put("employeeId", rs.getString("employee_id"));
                        row.put("attendanceDayId", rs.getString("attendance_day_id"));
                        row.put("punchedAt", rs.getString("punched_at"));
                        row.put("punchType", rs.getString("punch_type"));
                        row.put("source", rs.getString("source"));
                        row.put("workMode", rs.getString("work_mode"));
                        items.add(row);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    // =========================================================================
    // S2: Regularization Workflows, Approvals, Delegations, Finalization & Corrections
    // =========================================================================

    public Map<String, Object> listRegularizations(Hrm03SecurityContext ctx, String statusFilter) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            UUID selfEmpId = resolveOwnEmployeeId(conn, ctx.getTenantId(), ctx.getUserId());
            List<Map<String, Object>> items = new ArrayList<>();
            StringBuilder sql = new StringBuilder(
                    "SELECT r.id, r.employee_id, e.employee_no, r.attendance_date, r.request_type, r.requested_in, r.requested_out, " +
                    "r.status, r.document_ref_id, r.assigned_approver_id, r.proposed_status, r.row_version, r.created_at " +
                    "FROM hrm.attendance_regularizations r JOIN hrm.employees e ON e.id = r.employee_id " +
                    "WHERE r.tenant_id = ? AND r.deleted_at IS NULL ");
            if (!ctx.isHrOperator() && !ctx.isPrincipal() && !ctx.isCollegeAdmin() && !ctx.isHod()) {
                if (selfEmpId == null) return wrapItems(Collections.emptyList());
                sql.append("AND r.employee_id = ? ");
            }
            if (statusFilter != null && !statusFilter.isEmpty()) {
                sql.append("AND r.status = ? ");
            }
            sql.append("ORDER BY r.created_at DESC LIMIT 200");
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                int idx = 1;
                ps.setObject(idx++, ctx.getTenantId());
                if (!ctx.isHrOperator() && !ctx.isPrincipal() && !ctx.isCollegeAdmin() && !ctx.isHod()) {
                    ps.setObject(idx++, selfEmpId);
                }
                if (statusFilter != null && !statusFilter.isEmpty()) {
                    ps.setString(idx++, statusFilter);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("id", rs.getString("id"));
                        row.put("employeeId", rs.getString("employee_id"));
                        row.put("employeeNo", rs.getString("employee_no"));
                        row.put("attendanceDate", rs.getString("attendance_date"));
                        row.put("requestType", rs.getString("request_type"));
                        row.put("requestedIn", rs.getString("requested_in"));
                        row.put("requestedOut", rs.getString("requested_out"));
                        row.put("status", rs.getString("status"));
                        row.put("documentRefId", rs.getString("document_ref_id"));
                        row.put("assignedApproverId", rs.getString("assigned_approver_id"));
                        row.put("proposedStatus", rs.getString("proposed_status"));
                        row.put("rowVersion", rs.getInt("row_version"));
                        items.add(row);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> createRegularization(Hrm03SecurityContext ctx, Map<String, Object> body) throws SQLException {
        if (ctx.isCollegeAdmin() && !ctx.isHrOperator()) {
            // College Admin R04 is strictly view-only administratively; self-service only for own employee record
            UUID reqEmp = parseOptionalUuid(JsonUtil.str(body, "employeeId"));
            if (reqEmp != null) {
                throw new ProblemJson.ApiException(403, "HRM03_R04_VIEW_ONLY", "Forbidden",
                        "College Admin (R04) cannot create regularizations for other employees.");
            }
        }
        LocalDate attDate = LocalDate.parse(requireStr(body, "attendanceDate", "HRM03_ATTENDANCE_DATE_REQUIRED"));
        String reqType = requireStr(body, "requestType", "HRM03_REQUEST_TYPE_REQUIRED");
        String reason = requireStr(body, "reason", "HRM03_REASON_REQUIRED");
        UUID docRefId = parseOptionalUuid(JsonUtil.str(body, "documentRefId"));
        String reqInRaw = JsonUtil.str(body, "requestedIn");
        String reqOutRaw = JsonUtil.str(body, "requestedOut");
        Instant reqIn = (reqInRaw != null && !reqInRaw.isEmpty()) ? Instant.parse(reqInRaw) : null;
        Instant reqOut = (reqOutRaw != null && !reqOutRaw.isEmpty()) ? Instant.parse(reqOutRaw) : null;
        String proposedStatus = JsonUtil.str(body, "proposedStatus");

        if (reqIn != null && reqOut != null && reqOut.isBefore(reqIn)) {
            throw new ProblemJson.ApiException(422, "HRM03_INVALID_TIME_RANGE", "Unprocessable Entity",
                    "requestedOut cannot precede requestedIn.");
        }
        if (EVIDENCE_REQUIRED_CATEGORIES.contains(reqType) && docRefId == null) {
            throw new ProblemJson.ApiException(422, "HRM03_EVIDENCE_REQUIRED", "Unprocessable Entity",
                    "Supporting documentRefId from Shared Document Service is required for " + reqType);
        }

        return db.withTenantTransaction(ctx, conn -> {
            UUID ownEmpId = resolveOwnEmployeeId(conn, ctx.getTenantId(), ctx.getUserId());
            UUID bodyEmpId = parseOptionalUuid(JsonUtil.str(body, "employeeId"));
            UUID targetEmpId = (bodyEmpId != null && ctx.isHrOfficer()) ? bodyEmpId : ownEmpId;
            if (targetEmpId == null) {
                throw new ProblemJson.ApiException(403, "HRM03_EMPLOYEE_LINK_MISSING", "Forbidden",
                        "No active HRM-01 employee linkage found.");
            }
            if (bodyEmpId != null && !bodyEmpId.equals(ownEmpId) && !ctx.isHrOfficer()) {
                throw new ProblemJson.ApiException(403, "HRM03_SELF_SERVICE_ONLY", "Forbidden",
                        "Cannot create regularization on behalf of another employee.");
            }

            // Guard rail US-076: backdate window (default 7 days)
            ShiftPolicyContext sp = resolveShiftAndPolicy(conn, ctx.getTenantId(), targetEmpId, attDate);
            long daysOld = ChronoUnit.DAYS.between(attDate, LocalDate.now(sp.zone));
            if (daysOld > sp.backdateWindowDays) {
                throw new ProblemJson.ApiException(422, "HRM03_BACKDATE_WINDOW_EXCEEDED", "Unprocessable Entity",
                        "Regularization back-date exceeds policy window of " + sp.backdateWindowDays + " days.");
            }

            // Guard rail US-076: finalized/processed lock
            try (PreparedStatement dchk = conn.prepareStatement(
                    "SELECT lifecycle_state FROM hrm.attendance_days WHERE tenant_id = ? AND employee_id = ? AND attendance_date = ? AND deleted_at IS NULL")) {
                dchk.setObject(1, ctx.getTenantId());
                dchk.setObject(2, targetEmpId);
                dchk.setDate(3, Date.valueOf(attDate));
                try (ResultSet rs = dchk.executeQuery()) {
                    if (rs.next()) {
                        String st = rs.getString("lifecycle_state");
                        if ("FINALIZED".equals(st) || "PROCESSED".equals(st)) {
                            throw new ProblemJson.ApiException(409, "HRM03_DAY_FINALIZED", "Conflict",
                                    "Routine regularization rejected because day is " + st + ".");
                        }
                    }
                }
            }

            // Guard rail US-076: duplicate pending regularization
            try (PreparedStatement dup = conn.prepareStatement(
                    "SELECT 1 FROM hrm.attendance_regularizations WHERE tenant_id = ? AND employee_id = ? AND attendance_date = ? AND status IN ('DRAFT','SUBMITTED','PENDING_APPROVAL','RETURNED') AND deleted_at IS NULL LIMIT 1")) {
                dup.setObject(1, ctx.getTenantId());
                dup.setObject(2, targetEmpId);
                dup.setDate(3, Date.valueOf(attDate));
                try (ResultSet rs = dup.executeQuery()) {
                    if (rs.next()) {
                        throw new ProblemJson.ApiException(409, "HRM03_DUPLICATE_REGULARIZATION", "Conflict",
                                "An open regularization request already exists for this date.");
                    }
                }
            }

            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.attendance_regularizations (id, tenant_id, employee_id, attendance_date, request_type, requested_in, requested_out, reason, status, document_ref_id, on_behalf_by_actor_id, proposed_status, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, targetEmpId);
                ps.setDate(4, Date.valueOf(attDate));
                ps.setString(5, reqType);
                ps.setTimestamp(6, reqIn != null ? Timestamp.from(reqIn) : null);
                ps.setTimestamp(7, reqOut != null ? Timestamp.from(reqOut) : null);
                ps.setString(8, reason);
                ps.setObject(9, docRefId);
                ps.setObject(10, bodyEmpId != null && !bodyEmpId.equals(ownEmpId) ? ctx.getUserId() : null);
                ps.setString(11, proposedStatus);
                ps.setObject(12, ctx.getUserId());
                ps.executeUpdate();
            }
            regularizationCounter.incrementAndGet();
            writeHistory(conn, ctx, "REGULARIZATION", id, null, "DRAFT", "CREATE_DRAFT", "Type=" + reqType);
            writeAudit(conn, ctx, "REGULARIZATION_DRAFT_CREATED", "hrm.attendance_regularizations", id, "SUCCESS");

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("id", id.toString());
            res.put("employeeId", targetEmpId.toString());
            res.put("attendanceDate", attDate.toString());
            res.put("requestType", reqType);
            res.put("status", "DRAFT");
            res.put("rowVersion", 1);
            return res;
        });
    }

    public Map<String, Object> submitRegularization(Hrm03SecurityContext ctx, UUID regId, String idempotencyKey) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                Map<String, Object> cached = findIdempotentResponse(conn, ctx.getTenantId(), idempotencyKey, "POST", "/regularizations/" + regId + "/submit");
                if (cached != null) return cached;
            }
            RegRow reg = loadRegularization(conn, ctx.getTenantId(), regId);
            AttendanceCalculationEngine.assertRegularizationTransition(reg.status, "PENDING_APPROVAL");
            UUID approverId = resolveRegularizationApprover(conn, ctx.getTenantId(), reg.employeeId, reg.attendanceDate);

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.attendance_regularizations SET status = 'PENDING_APPROVAL', assigned_approver_id = ?, submitted_at = now(), updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE tenant_id = ? AND id = ? AND row_version = ?")) {
                ps.setObject(1, approverId);
                ps.setObject(2, ctx.getUserId());
                ps.setObject(3, ctx.getTenantId());
                ps.setObject(4, regId);
                ps.setInt(5, reg.rowVersion);
                if (ps.executeUpdate() == 0) {
                    throw new ProblemJson.ApiException(409, "HRM03_CONCURRENT_MODIFICATION", "Conflict", "Regularization modified concurrently.");
                }
            }

            Map<String, Object> ev = new LinkedHashMap<>();
            ev.put("regularizationId", regId.toString());
            ev.put("employeeId", reg.employeeId.toString());
            ev.put("attendanceDate", reg.attendanceDate.toString());
            persistOutbox(conn, ctx, "REGULARIZATION", regId, "AttendanceRegularizationSubmitted", ev);
            writeHistory(conn, ctx, "REGULARIZATION", regId, reg.status, "PENDING_APPROVAL", "SUBMIT", "AssignedApprover=" + approverId);
            writeAudit(conn, ctx, "REGULARIZATION_SUBMITTED", "hrm.attendance_regularizations", regId, "SUCCESS");
            notificationAdapter.sendAttendanceNotification(ctx.getTenantId(), approverId != null ? approverId : reg.employeeId,
                    "HRM03_REGULARIZATION_SUBMITTED", ctx.getCorrelationId());

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("id", regId.toString());
            res.put("status", "PENDING_APPROVAL");
            res.put("assignedApproverId", approverId != null ? approverId.toString() : null);
            res.put("rowVersion", reg.rowVersion + 1);
            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                saveIdempotentResponse(conn, ctx, idempotencyKey, "POST", "/regularizations/" + regId + "/submit", 200, res);
            }
            return res;
        });
    }

    public Map<String, Object> decideRegularization(Hrm03SecurityContext ctx, UUID regId, String action,
                                                    Map<String, Object> body, String idempotencyKey) throws SQLException {
        String remarks = requireStr(body, "remarks", "HRM03_REMARKS_REQUIRED");
        return db.withTenantTransaction(ctx, conn -> {
            if ("approve".equals(action) && idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                Map<String, Object> cached = findIdempotentResponse(conn, ctx.getTenantId(), idempotencyKey, "POST", "/regularizations/" + regId + "/approve");
                if (cached != null) return cached;
            }
            RegRow reg = loadRegularization(conn, ctx.getTenantId(), regId);
            UUID selfEmpId = resolveOwnEmployeeId(conn, ctx.getTenantId(), ctx.getUserId());

            if ("withdraw".equals(action)) {
                if (!reg.employeeId.equals(selfEmpId)) {
                    throw new ProblemJson.ApiException(403, "HRM03_WITHDRAW_FORBIDDEN", "Forbidden", "Only requester may withdraw.");
                }
                AttendanceCalculationEngine.assertRegularizationTransition(reg.status, "WITHDRAWN");
                updateRegStatus(conn, ctx, reg, "WITHDRAWN");
                writeHistory(conn, ctx, "REGULARIZATION", regId, reg.status, "WITHDRAWN", "WITHDRAW", "Requester withdrew");
                return statusRes(regId, "WITHDRAWN", reg.rowVersion + 1);
            }

            if ("record-external-approval".equals(action)) {
                requireHrManager(ctx, "Only HR Manager (R17) may record external approval for Principal (R05).");
                String extRef = requireStr(body, "externalApprovalRef", "HRM03_EXTERNAL_REF_REQUIRED");
                return finalizeApprovedRegularization(conn, ctx, reg, "EXTERNAL_RECORDED", extRef, remarks, null, idempotencyKey);
            }

            // HRM03-OPEN-08: HR Manager (R17) excluded from routine line approval
            if (ctx.isHrManager() && !ctx.isPrincipal() && !ctx.isHod()) {
                throw new ProblemJson.ApiException(403, "HRM03_HR_LINE_APPROVAL_BLOCKED", "Forbidden",
                        "HR Manager (R17) does not perform routine line regularization approvals.");
            }
            if (!ctx.isHod() && !ctx.isPrincipal()) {
                throw new ProblemJson.ApiException(403, "HRM03_APPROVER_FORBIDDEN", "Forbidden",
                        "Only HOD (R08) or Principal (R05) may decide regularizations.");
            }
            // SoD US-019: block self-approval
            if (reg.employeeId.equals(selfEmpId)) {
                throw new ProblemJson.ApiException(403, "HRM03_SOD_SELF_APPROVAL_BLOCKED", "Forbidden",
                        "Requester cannot approve, reject, or return their own regularization request.");
            }
            // HOD department scope check (US-013)
            if (ctx.isHod() && ctx.getDepartmentId() != null) {
                UUID empDept = lookupEmployeeDepartment(conn, ctx.getTenantId(), reg.employeeId);
                if (empDept != null && !empDept.equals(ctx.getDepartmentId())) {
                    throw new ProblemJson.ApiException(403, "HRM03_HOD_DEPT_SCOPE_DENIED", "Forbidden",
                            "HOD (R08) cannot decide regularizations outside own department.");
                }
            }

            if ("reject".equals(action)) {
                AttendanceCalculationEngine.assertRegularizationTransition(reg.status, "REJECTED");
                updateRegStatus(conn, ctx, reg, "REJECTED");
                insertApprovalRow(conn, ctx, regId, "REJECTED", null, null, remarks);
                Map<String, Object> ev = new LinkedHashMap<>();
                ev.put("regularizationId", regId.toString());
                ev.put("employeeId", reg.employeeId.toString());
                persistOutbox(conn, ctx, "REGULARIZATION", regId, "AttendanceRegularizationRejected", ev);
                writeHistory(conn, ctx, "REGULARIZATION", regId, reg.status, "REJECTED", "REJECT", "Rejected");
                writeAudit(conn, ctx, "REGULARIZATION_REJECTED", "hrm.attendance_regularizations", regId, "SUCCESS");
                notificationAdapter.sendAttendanceNotification(ctx.getTenantId(), reg.employeeId, "HRM03_REGULARIZATION_REJECTED", ctx.getCorrelationId());
                return statusRes(regId, "REJECTED", reg.rowVersion + 1);
            }

            if ("return".equals(action)) {
                AttendanceCalculationEngine.assertRegularizationTransition(reg.status, "RETURNED");
                updateRegStatus(conn, ctx, reg, "RETURNED");
                insertApprovalRow(conn, ctx, regId, "RETURNED", null, null, remarks);
                writeHistory(conn, ctx, "REGULARIZATION", regId, reg.status, "RETURNED", "RETURN", "Returned for rework");
                writeAudit(conn, ctx, "REGULARIZATION_RETURNED", "hrm.attendance_regularizations", regId, "SUCCESS");
                return statusRes(regId, "RETURNED", reg.rowVersion + 1);
            }

            if ("approve".equals(action)) {
                AttendanceCalculationEngine.assertRegularizationTransition(reg.status, "APPROVED");
                return finalizeApprovedRegularization(conn, ctx, reg, "APPROVED", null, remarks, null, idempotencyKey);
            }

            throw new ProblemJson.ApiException(400, "HRM03_UNKNOWN_ACTION", "Bad Request", "Unknown action: " + action);
        });
    }

    private Map<String, Object> finalizeApprovedRegularization(Connection conn, Hrm03SecurityContext ctx, RegRow reg,
                                                             String decision, String externalRef, String remarks,
                                                             UUID delegationId, String idempotencyKey) throws SQLException {
        insertApprovalRow(conn, ctx, reg.id, decision, delegationId, externalRef, remarks);
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE hrm.attendance_regularizations SET status = 'FINALIZED', decided_at = now(), updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE tenant_id = ? AND id = ? AND row_version = ?")) {
            ps.setObject(1, ctx.getUserId());
            ps.setObject(2, ctx.getTenantId());
            ps.setObject(3, reg.id);
            ps.setInt(4, reg.rowVersion);
            if (ps.executeUpdate() == 0) {
                throw new ProblemJson.ApiException(409, "HRM03_CONCURRENT_MODIFICATION", "Conflict", "Regularization modified concurrently.");
            }
        }

        ShiftPolicyContext sp = resolveShiftAndPolicy(conn, ctx.getTenantId(), reg.employeeId, reg.attendanceDate);
        DailyRecordRow dayRow = loadOrCreateDailyRecord(conn, ctx, reg.employeeId, reg.attendanceDate, sp);
        String beforeJson = "{\"status\":\"" + dayRow.status + "\",\"lifecycleState\":\"" + dayRow.lifecycleState + "\"}";

        String newStatus = reg.proposedStatus != null && !reg.proposedStatus.isEmpty() ? reg.proposedStatus
                : ("WORK_FROM_HOME".equals(reg.requestType) ? "WORK_FROM_HOME"
                : ("OFFICIAL_DUTY".equals(reg.requestType) || "FIELD_DUTY".equals(reg.requestType) ? "OFFICIAL_DUTY" : "PRESENT"));

        try (PreparedStatement upd = conn.prepareStatement(
                "UPDATE hrm.attendance_days SET first_in = COALESCE(?, first_in), last_out = COALESCE(?, last_out), " +
                "status = ?, lifecycle_state = 'FINALIZED', is_regularized = true, finalized_at = now(), updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                "WHERE tenant_id = ? AND id = ?")) {
            upd.setTimestamp(1, reg.requestedIn != null ? Timestamp.from(reg.requestedIn) : null);
            upd.setTimestamp(2, reg.requestedOut != null ? Timestamp.from(reg.requestedOut) : null);
            upd.setString(3, newStatus);
            upd.setObject(4, ctx.getUserId());
            upd.setObject(5, ctx.getTenantId());
            upd.setObject(6, dayRow.id);
            upd.executeUpdate();
        }

        String afterJson = "{\"status\":\"" + newStatus + "\",\"lifecycleState\":\"FINALIZED\",\"isRegularized\":true}";
        insertAdjustment(conn, ctx, dayRow.id, reg.employeeId, reg.id, "REGULARIZATION_APPROVAL", reg.requestType, beforeJson, afterJson);

        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("regularizationId", reg.id.toString());
        ev.put("attendanceDayId", dayRow.id.toString());
        ev.put("employeeId", reg.employeeId.toString());
        ev.put("attendanceDate", reg.attendanceDate.toString());
        ev.put("status", newStatus);
        persistOutbox(conn, ctx, "REGULARIZATION", reg.id, "AttendanceRegularizationApproved", ev);
        persistOutbox(conn, ctx, "ATTENDANCE_DAY", dayRow.id, "AttendanceFinalized", ev);
        writeHistory(conn, ctx, "REGULARIZATION", reg.id, reg.status, "FINALIZED", "APPROVE", "Decision=" + decision);
        writeAudit(conn, ctx, "REGULARIZATION_APPROVED", "hrm.attendance_regularizations", reg.id, "SUCCESS");
        notificationAdapter.sendAttendanceNotification(ctx.getTenantId(), reg.employeeId, "HRM03_REGULARIZATION_APPROVED", ctx.getCorrelationId());

        Map<String, Object> res = statusRes(reg.id, "FINALIZED", reg.rowVersion + 1);
        res.put("attendanceDayId", dayRow.id.toString());
        res.put("attendanceStatus", newStatus);
        if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
            saveIdempotentResponse(conn, ctx, idempotencyKey, "POST", "/regularizations/" + reg.id + "/approve", 200, res);
        }
        return res;
    }

    public Map<String, Object> adminAdjustAttendance(Hrm03SecurityContext ctx, Map<String, Object> body, String idempotencyKey) throws SQLException {
        requireHrOperator(ctx, "Only HR Manager (R17) or HR Officer (R18) may perform administrative attendance adjustments.");
        UUID employeeId = parseUuid(requireStr(body, "employeeId", "HRM03_EMPLOYEE_REQUIRED"), "employeeId");
        LocalDate attDate = LocalDate.parse(requireStr(body, "attendanceDate", "HRM03_DATE_REQUIRED"));
        String reasonCode = requireStr(body, "reasonCode", "HRM03_REASON_CODE_REQUIRED");
        String newStatus = requireStr(body, "status", "HRM03_STATUS_REQUIRED");
        Integer expectedVersion = JsonUtil.integer(body, "rowVersion");

        return db.withTenantTransaction(ctx, conn -> {
            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                Map<String, Object> cached = findIdempotentResponse(conn, ctx.getTenantId(), idempotencyKey, "POST", "/adjustments");
                if (cached != null) return cached;
            }
            ShiftPolicyContext sp = resolveShiftAndPolicy(conn, ctx.getTenantId(), employeeId, attDate);
            DailyRecordRow dayRow = loadOrCreateDailyRecord(conn, ctx, employeeId, attDate, sp);
            if (expectedVersion != null && expectedVersion != dayRow.rowVersion) {
                throw new ProblemJson.ApiException(409, "HRM03_CONCURRENT_MODIFICATION", "Conflict", "Stale rowVersion.");
            }

            boolean wasFinalized = "FINALIZED".equals(dayRow.lifecycleState) || "PROCESSED".equals(dayRow.lifecycleState);
            if (wasFinalized && !ctx.isHrManager()) {
                throw new ProblemJson.ApiException(403, "HRM03_POST_FINALIZATION_HR_MANAGER_ONLY", "Forbidden",
                        "Post-finalization corrections are restricted to HR Manager (R17).");
            }

            String beforeJson = "{\"status\":\"" + dayRow.status + "\",\"lifecycleState\":\"" + dayRow.lifecycleState + "\"}";
            String afterJson = "{\"status\":\"" + newStatus + "\",\"lifecycleState\":\"" + dayRow.lifecycleState + "\"}";
            String adjType = wasFinalized ? "POST_FINALIZATION_RESTATEMENT" : "ADMIN_ADJUSTMENT";

            try (PreparedStatement upd = conn.prepareStatement(
                    "UPDATE hrm.attendance_days SET status = ?, is_regularized = true, updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE tenant_id = ? AND id = ? AND row_version = ?")) {
                upd.setString(1, newStatus);
                upd.setObject(2, ctx.getUserId());
                upd.setObject(3, ctx.getTenantId());
                upd.setObject(4, dayRow.id);
                upd.setInt(5, dayRow.rowVersion);
                if (upd.executeUpdate() == 0) {
                    throw new ProblemJson.ApiException(409, "HRM03_CONCURRENT_MODIFICATION", "Conflict", "Concurrent modification.");
                }
            }

            UUID adjId = insertAdjustment(conn, ctx, dayRow.id, employeeId, null, adjType, reasonCode, beforeJson, afterJson);
            Map<String, Object> ev = new LinkedHashMap<>();
            ev.put("adjustmentId", adjId.toString());
            ev.put("attendanceDayId", dayRow.id.toString());
            ev.put("employeeId", employeeId.toString());
            ev.put("attendanceDate", attDate.toString());
            ev.put("status", newStatus);
            ev.put("restatement", wasFinalized);
            persistOutbox(conn, ctx, "ATTENDANCE_DAY", dayRow.id, wasFinalized ? "AttendanceCorrected" : "AttendanceUpdated", ev);
            writeHistory(conn, ctx, "ATTENDANCE_DAY", dayRow.id, dayRow.status, newStatus, adjType, reasonCode);
            writeAudit(conn, ctx, "ATTENDANCE_ADJUSTED", "hrm.attendance_adjustments", adjId, "SUCCESS");

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("adjustmentId", adjId.toString());
            res.put("attendanceDayId", dayRow.id.toString());
            res.put("status", newStatus);
            res.put("restatementPublished", wasFinalized);
            res.put("rowVersion", dayRow.rowVersion + 1);
            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                saveIdempotentResponse(conn, ctx, idempotencyKey, "POST", "/adjustments", 200, res);
            }
            return res;
        });
    }

    public Map<String, Object> createDelegation(Hrm03SecurityContext ctx, Map<String, Object> body) throws SQLException {
        if (!ctx.isHod() && !ctx.isPrincipal() && !ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM03_DELEGATION_FORBIDDEN", "Forbidden", "Only HOD, Principal, or HR Manager may delegate.");
        }
        UUID delegateId = parseUuid(requireStr(body, "delegateId", "HRM03_DELEGATE_REQUIRED"), "delegateId");
        String scopeType = optStr(body, "scopeType", "DEPARTMENT");
        UUID scopeRefId = parseUuid(requireStr(body, "scopeRefId", "HRM03_SCOPE_REF_REQUIRED"), "scopeRefId");
        LocalDate validFrom = LocalDate.parse(requireStr(body, "validFrom", "HRM03_VALID_FROM_REQUIRED"));
        LocalDate validTo = LocalDate.parse(requireStr(body, "validTo", "HRM03_VALID_TO_REQUIRED"));
        if (delegateId.equals(ctx.getUserId())) {
            throw new ProblemJson.ApiException(422, "HRM03_SELF_DELEGATION_BLOCKED", "Unprocessable Entity", "Cannot delegate to self.");
        }
        if (validTo.isBefore(validFrom)) {
            throw new ProblemJson.ApiException(422, "HRM03_INVALID_DATE_RANGE", "Unprocessable Entity", "validTo must be >= validFrom.");
        }
        return db.withTenantTransaction(ctx, conn -> {
            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.attendance_delegations (id, tenant_id, delegator_id, delegate_id, scope_type, scope_ref_id, valid_from, valid_to, reason, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, ctx.getUserId());
                ps.setObject(4, delegateId);
                ps.setString(5, scopeType);
                ps.setObject(6, scopeRefId);
                ps.setDate(7, Date.valueOf(validFrom));
                ps.setDate(8, Date.valueOf(validTo));
                ps.setString(9, JsonUtil.str(body, "reason"));
                ps.setObject(10, ctx.getUserId());
                ps.executeUpdate();
            }
            writeAudit(conn, ctx, "DELEGATION_CREATED", "hrm.attendance_delegations", id, "SUCCESS");
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("id", id.toString());
            res.put("delegateId", delegateId.toString());
            res.put("scopeType", scopeType);
            return res;
        });
    }

    public Map<String, Object> finalizePeriod(Hrm03SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may finalize attendance periods.");
        LocalDate fromDate = LocalDate.parse(requireStr(body, "fromDate", "HRM03_FROM_DATE_REQUIRED"));
        LocalDate toDate = LocalDate.parse(requireStr(body, "toDate", "HRM03_TO_DATE_REQUIRED"));
        return db.withTenantTransaction(ctx, conn -> {
            int count = 0;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.attendance_days SET lifecycle_state = 'FINALIZED', locked = true, finalized_at = now(), updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND attendance_date >= ? AND attendance_date <= ? AND lifecycle_state = 'CALCULATED' AND deleted_at IS NULL")) {
                ps.setObject(1, ctx.getUserId());
                ps.setObject(2, ctx.getTenantId());
                ps.setDate(3, Date.valueOf(fromDate));
                ps.setDate(4, Date.valueOf(toDate));
                count = ps.executeUpdate();
            }
            Map<String, Object> ev = new LinkedHashMap<>();
            ev.put("fromDate", fromDate.toString());
            ev.put("toDate", toDate.toString());
            ev.put("finalizedCount", count);
            persistOutbox(conn, ctx, "ATTENDANCE_PERIOD", ctx.getTenantId(), "AttendanceFinalized", ev);
            writeAudit(conn, ctx, "PERIOD_FINALIZED", "hrm.attendance_days", ctx.getTenantId(), "SUCCESS");
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("finalizedCount", count);
            res.put("fromDate", fromDate.toString());
            res.put("toDate", toDate.toString());
            return res;
        });
    }

    public Map<String, Object> acknowledgePayroll(Hrm03SecurityContext ctx, Map<String, Object> body) throws SQLException {
        if (!ctx.isApiClient() && !ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM03_PAYROLL_ACK_FORBIDDEN", "Forbidden", "Only HRM-05 or HR Manager may acknowledge payroll receipt.");
        }
        LocalDate fromDate = LocalDate.parse(requireStr(body, "fromDate", "HRM03_FROM_DATE_REQUIRED"));
        LocalDate toDate = LocalDate.parse(requireStr(body, "toDate", "HRM03_TO_DATE_REQUIRED"));
        return db.withTenantTransaction(ctx, conn -> {
            int count;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.attendance_days SET lifecycle_state = 'PROCESSED', processed_at = now(), updated_at = now(), row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND attendance_date >= ? AND attendance_date <= ? AND lifecycle_state = 'FINALIZED' AND deleted_at IS NULL")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setDate(2, Date.valueOf(fromDate));
                ps.setDate(3, Date.valueOf(toDate));
                count = ps.executeUpdate();
            }
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("processedCount", count);
            res.put("lifecycleState", "PROCESSED");
            return res;
        });
    }

    // =========================================================================
    // S3: Leave-Aware Absence Reconciliation & Summaries
    // =========================================================================

    public Map<String, Object> runAbsenceReconciliation(Hrm03SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrOperator(ctx, "Only HR Manager (R17) or HR Officer (R18) may run absence reconciliation.");
        LocalDate targetDate = LocalDate.parse(optStr(body, "attendanceDate", LocalDate.now().toString()));
        Hrm02Client.LeaveOutcomesResult leaveRes = hrm02Client.fetchLeaveOutcomes(ctx, targetDate, targetDate);
        Set<LocalDate> holidays = hrm02Client.fetchHolidayDates(ctx, targetDate.getYear());
        boolean isHoliday = holidays.contains(targetDate);
        boolean isWeeklyOff = targetDate.getDayOfWeek() == DayOfWeek.SUNDAY;

        Set<String> employeesOnLeave = new HashSet<>();
        if (leaveRes.available) {
            for (Map<String, Object> item : leaveRes.items) {
                String empId = JsonUtil.str(item, "employeeId");
                if (empId != null) employeesOnLeave.add(empId);
            }
        }

        return db.withTenantTransaction(ctx, conn -> {
            int markedAbsent = 0;
            int markedOnLeave = 0;
            int deferred = 0;
            int preserved = 0;

            List<UUID> employees = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id FROM hrm.employees WHERE tenant_id = ? AND deleted_at IS NULL AND status IN ('ACTIVE','PROBATION')")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) employees.add((UUID) rs.getObject(1));
                }
            }

            for (UUID empId : employees) {
                if (isHoliday || isWeeklyOff) {
                    preserved++;
                    continue;
                }
                // Check pending regularization (step 7)
                boolean hasPendingReg = false;
                try (PreparedStatement rchk = conn.prepareStatement(
                        "SELECT 1 FROM hrm.attendance_regularizations WHERE tenant_id = ? AND employee_id = ? AND attendance_date = ? AND status IN ('SUBMITTED','PENDING_APPROVAL','RETURNED') AND deleted_at IS NULL LIMIT 1")) {
                    rchk.setObject(1, ctx.getTenantId());
                    rchk.setObject(2, empId);
                    rchk.setDate(3, Date.valueOf(targetDate));
                    try (ResultSet rs = rchk.executeQuery()) { hasPendingReg = rs.next(); }
                }
                if (hasPendingReg) { preserved++; continue; }

                // Check existing punches / non-absent status (step 5 & 6)
                DailyRecordRow day = findDailyRecord(conn, ctx.getTenantId(), empId, targetDate);
                if (day != null && (day.firstIn != null || "OFFICIAL_DUTY".equals(day.status) || "WORK_FROM_HOME".equals(day.status))) {
                    preserved++;
                    continue;
                }

                if (!leaveRes.available) {
                    // US-043: Never invent leave status when HRM-02 is unavailable
                    if (day == null) {
                        day = loadOrCreateDailyRecord(conn, ctx, empId, targetDate, resolveShiftAndPolicy(conn, ctx.getTenantId(), empId, targetDate));
                    }
                    try (PreparedStatement upd = conn.prepareStatement(
                            "UPDATE hrm.attendance_days SET reconciliation_status = 'RECONCILIATION_DEFERRED', updated_at = now() WHERE tenant_id = ? AND id = ?")) {
                        upd.setObject(1, ctx.getTenantId());
                        upd.setObject(2, day.id);
                        upd.executeUpdate();
                    }
                    deferred++;
                    continue;
                }

                if (employeesOnLeave.contains(empId.toString())) {
                    if (day == null) day = loadOrCreateDailyRecord(conn, ctx, empId, targetDate, resolveShiftAndPolicy(conn, ctx.getTenantId(), empId, targetDate));
                    try (PreparedStatement upd = conn.prepareStatement(
                            "UPDATE hrm.attendance_days SET status = 'ON_LEAVE', lifecycle_state = 'CALCULATED', reconciliation_status = 'RECONCILED', updated_at = now() WHERE tenant_id = ? AND id = ?")) {
                        upd.setObject(1, ctx.getTenantId());
                        upd.setObject(2, day.id);
                        upd.executeUpdate();
                    }
                    markedOnLeave++;
                    continue;
                }

                if (day == null) day = loadOrCreateDailyRecord(conn, ctx, empId, targetDate, resolveShiftAndPolicy(conn, ctx.getTenantId(), empId, targetDate));
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.attendance_days SET status = 'ABSENT', lifecycle_state = 'CALCULATED', reconciliation_status = 'RECONCILED', updated_at = now() WHERE tenant_id = ? AND id = ?")) {
                    upd.setObject(1, ctx.getTenantId());
                    upd.setObject(2, day.id);
                    upd.executeUpdate();
                }
                markedAbsent++;
                absenceReconciledCounter.incrementAndGet();
                Map<String, Object> ev = new LinkedHashMap<>();
                ev.put("attendanceDayId", day.id.toString());
                ev.put("employeeId", empId.toString());
                ev.put("attendanceDate", targetDate.toString());
                persistOutbox(conn, ctx, "ATTENDANCE_DAY", day.id, "EmployeeMarkedAbsent", ev);
            }

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("attendanceDate", targetDate.toString());
            res.put("hrm02Available", leaveRes.available);
            res.put("markedAbsent", markedAbsent);
            res.put("markedOnLeave", markedOnLeave);
            res.put("reconciliationDeferred", deferred);
            res.put("preserved", preserved);
            return res;
        });
    }

    public Map<String, Object> rebuildSummaries(Hrm03SecurityContext ctx, int year, int month) throws SQLException {
        requireHrOperator(ctx, "Only HR Manager (R17) or HR Officer (R18) may rebuild attendance summaries.");
        LocalDate from = LocalDate.of(year, month, 1);
        LocalDate to = from.withDayOfMonth(from.lengthOfMonth());
        return db.withTenantTransaction(ctx, conn -> {
            int empCount = 0;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.attendance_monthly_summaries (id, tenant_id, employee_id, summary_year, summary_month, present_days, absent_days, half_days, leave_days, holiday_days, weekly_off_days, late_count, early_departure_count, worked_minutes_total, overtime_minutes_total, finalized_days, processed_days, rebuilt_at) " +
                    "SELECT gen_random_uuid(), tenant_id, employee_id, ?, ?, " +
                    "COUNT(*) FILTER (WHERE status IN ('PRESENT','WORK_FROM_HOME','OFFICIAL_DUTY')), " +
                    "COUNT(*) FILTER (WHERE status = 'ABSENT'), " +
                    "COUNT(*) FILTER (WHERE status = 'HALF_DAY'), " +
                    "COUNT(*) FILTER (WHERE status IN ('ON_LEAVE','LEAVE')), " +
                    "COUNT(*) FILTER (WHERE status = 'HOLIDAY'), " +
                    "COUNT(*) FILTER (WHERE status IN ('WEEKLY_OFF','WEEK_OFF')), " +
                    "COUNT(*) FILTER (WHERE is_late = true), " +
                    "COUNT(*) FILTER (WHERE is_early_departure = true), " +
                    "COALESCE(SUM(worked_minutes), 0), COALESCE(SUM(overtime_minutes), 0), " +
                    "COUNT(*) FILTER (WHERE lifecycle_state = 'FINALIZED'), " +
                    "COUNT(*) FILTER (WHERE lifecycle_state = 'PROCESSED'), now() " +
                    "FROM hrm.attendance_days WHERE tenant_id = ? AND attendance_date >= ? AND attendance_date <= ? AND deleted_at IS NULL " +
                    "GROUP BY tenant_id, employee_id " +
                    "ON CONFLICT (tenant_id, employee_id, summary_year, summary_month) DO UPDATE SET " +
                    "present_days = EXCLUDED.present_days, absent_days = EXCLUDED.absent_days, half_days = EXCLUDED.half_days, " +
                    "leave_days = EXCLUDED.leave_days, holiday_days = EXCLUDED.holiday_days, weekly_off_days = EXCLUDED.weekly_off_days, " +
                    "late_count = EXCLUDED.late_count, early_departure_count = EXCLUDED.early_departure_count, " +
                    "worked_minutes_total = EXCLUDED.worked_minutes_total, overtime_minutes_total = EXCLUDED.overtime_minutes_total, " +
                    "finalized_days = EXCLUDED.finalized_days, processed_days = EXCLUDED.processed_days, rebuilt_at = now()")) {
                ps.setInt(1, year);
                ps.setInt(2, month);
                ps.setObject(3, ctx.getTenantId());
                ps.setDate(4, Date.valueOf(from));
                ps.setDate(5, Date.valueOf(to));
                empCount = ps.executeUpdate();
            }
            Map<String, Object> ev = new LinkedHashMap<>();
            ev.put("year", year);
            ev.put("month", month);
            ev.put("employeesSummarized", empCount);
            persistOutbox(conn, ctx, "ATTENDANCE_SUMMARY", ctx.getTenantId(), "AttendanceSummaryGenerated", ev);

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("year", year);
            res.put("month", month);
            res.put("employeesSummarized", empCount);
            return res;
        });
    }

    public Map<String, Object> getMonthlySummaries(Hrm03SecurityContext ctx, int year, int month, UUID employeeIdFilter) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            UUID selfEmpId = resolveOwnEmployeeId(conn, ctx.getTenantId(), ctx.getUserId());
            UUID effectiveEmp = employeeIdFilter;
            if (!ctx.isHrOperator() && !ctx.isPrincipal() && !ctx.isCollegeAdmin() && !ctx.isHod()) {
                effectiveEmp = selfEmpId;
                if (effectiveEmp == null) return wrapItems(Collections.emptyList());
            }
            List<Map<String, Object>> items = new ArrayList<>();
            StringBuilder sql = new StringBuilder(
                    "SELECT m.*, e.employee_no FROM hrm.attendance_monthly_summaries m JOIN hrm.employees e ON e.id = m.employee_id " +
                    "WHERE m.tenant_id = ? AND m.summary_year = ? AND m.summary_month = ? ");
            if (effectiveEmp != null) sql.append("AND m.employee_id = ? ");
            sql.append("ORDER BY e.employee_no ASC LIMIT 200");
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                ps.setObject(1, ctx.getTenantId());
                ps.setInt(2, year);
                ps.setInt(3, month);
                if (effectiveEmp != null) ps.setObject(4, effectiveEmp);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("employeeId", rs.getString("employee_id"));
                        row.put("employeeNo", rs.getString("employee_no"));
                        row.put("year", rs.getInt("summary_year"));
                        row.put("month", rs.getInt("summary_month"));
                        row.put("presentDays", rs.getDouble("present_days"));
                        row.put("absentDays", rs.getDouble("absent_days"));
                        row.put("halfDays", rs.getDouble("half_days"));
                        row.put("leaveDays", rs.getDouble("leave_days"));
                        row.put("lateCount", rs.getInt("late_count"));
                        row.put("workedMinutesTotal", rs.getInt("worked_minutes_total"));
                        row.put("overtimeMinutesTotal", rs.getInt("overtime_minutes_total"));
                        row.put("finalizedDays", rs.getInt("finalized_days"));
                        row.put("processedDays", rs.getInt("processed_days"));
                        items.add(row);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    // =========================================================================
    // S4: Cross-Service Contracts (HRM-01/02 Inbound, HRM-02 Presence, HRM-05, HRM-08)
    // =========================================================================

    public Map<String, Object> getLeavePresenceLookup(Hrm03SecurityContext ctx, UUID employeeId, LocalDate fromDate, LocalDate toDate) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT attendance_date, status, lifecycle_state, first_in, last_out, worked_minutes " +
                    "FROM hrm.attendance_days WHERE tenant_id = ? AND employee_id = ? AND attendance_date >= ? AND attendance_date <= ? AND deleted_at IS NULL ORDER BY attendance_date ASC")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, employeeId);
                ps.setDate(3, Date.valueOf(fromDate));
                ps.setDate(4, Date.valueOf(toDate));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("attendanceDate", rs.getString("attendance_date"));
                        String st = rs.getString("status");
                        boolean present = "PRESENT".equals(st) || "HALF_DAY".equals(st) || "WORK_FROM_HOME".equals(st) || "OFFICIAL_DUTY".equals(st) || rs.getTimestamp("first_in") != null;
                        m.put("isPresent", present);
                        m.put("status", st);
                        m.put("lifecycleState", rs.getString("lifecycle_state"));
                        m.put("workedMinutes", rs.getObject("worked_minutes"));
                        items.add(m);
                    }
                }
            }
            Map<String, Object> res = wrapItems(items);
            res.put("contractVersion", "v1.1");
            res.put("employeeId", employeeId.toString());
            return res;
        });
    }

    public Map<String, Object> getPayrollFacts(Hrm03SecurityContext ctx, LocalDate fromDate, LocalDate toDate) throws SQLException {
        // US-050: Attendance facts only — zero salary math and zero duplicate unpaid-leave counts
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT ad.employee_id, e.employee_no, " +
                    "COUNT(*) FILTER (WHERE ad.status IN ('PRESENT','WORK_FROM_HOME','OFFICIAL_DUTY')) AS present_days, " +
                    "COUNT(*) FILTER (WHERE ad.status = 'HALF_DAY') AS half_days, " +
                    "COUNT(*) FILTER (WHERE ad.status = 'ABSENT') AS absent_days, " +
                    "COALESCE(SUM(ad.overtime_minutes), 0) AS overtime_minutes " +
                    "FROM hrm.attendance_days ad JOIN hrm.employees e ON e.id = ad.employee_id " +
                    "WHERE ad.tenant_id = ? AND ad.attendance_date >= ? AND ad.attendance_date <= ? AND ad.lifecycle_state IN ('FINALIZED','PROCESSED') AND ad.deleted_at IS NULL " +
                    "GROUP BY ad.employee_id, e.employee_no")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setDate(2, Date.valueOf(fromDate));
                ps.setDate(3, Date.valueOf(toDate));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("employeeId", rs.getString("employee_id"));
                        m.put("employeeNo", rs.getString("employee_no"));
                        m.put("presentDays", rs.getInt("present_days"));
                        m.put("halfDays", rs.getInt("half_days"));
                        m.put("absentDays", rs.getInt("absent_days"));
                        m.put("overtimeMinutes", rs.getInt("overtime_minutes"));
                        items.add(m);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> getAnalyticsProjections(Hrm03SecurityContext ctx, LocalDate fromDate, LocalDate toDate) throws SQLException {
        // US-051: Allowlisted aggregated projections only (zero deviceId, GPS, or regularization notes)
        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> m = new LinkedHashMap<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) AS total_records, " +
                    "COUNT(*) FILTER (WHERE status IN ('PRESENT','WORK_FROM_HOME','OFFICIAL_DUTY')) AS present_total, " +
                    "COUNT(*) FILTER (WHERE status = 'ABSENT') AS absent_total, " +
                    "COUNT(*) FILTER (WHERE is_late = true) AS late_total, " +
                    "COALESCE(SUM(overtime_minutes), 0) AS overtime_minutes_total " +
                    "FROM hrm.attendance_days WHERE tenant_id = ? AND attendance_date >= ? AND attendance_date <= ? AND deleted_at IS NULL")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setDate(2, Date.valueOf(fromDate));
                ps.setDate(3, Date.valueOf(toDate));
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        m.put("totalRecords", rs.getInt("total_records"));
                        m.put("presentTotal", rs.getInt("present_total"));
                        m.put("absentTotal", rs.getInt("absent_total"));
                        m.put("lateTotal", rs.getInt("late_total"));
                        m.put("overtimeMinutesTotal", rs.getInt("overtime_minutes_total"));
                    }
                }
            }
            return m;
        });
    }

    public Map<String, Object> handleHrm01Event(Hrm03SecurityContext ctx, Map<String, Object> body) throws SQLException {
        String eventId = requireStr(body, "eventId", "HRM03_EVENT_ID_REQUIRED");
        String eventType = requireStr(body, "eventType", "HRM03_EVENT_TYPE_REQUIRED");
        UUID employeeId = parseUuid(requireStr(body, "employeeId", "HRM03_EMPLOYEE_REQUIRED"), "employeeId");

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> cached = findIdempotentResponse(conn, ctx.getTenantId(), eventId, "POST", "/integrations/hrm01/events");
            if (cached != null) return cached;

            int closedShifts = 0;
            int reroutedRegs = 0;
            if ("EmployeeSeparated".equals(eventType)) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.shift_assignments SET valid_to = COALESCE(valid_to, CURRENT_DATE), updated_at = now() " +
                        "WHERE tenant_id = ? AND employee_id = ? AND (valid_to IS NULL OR valid_to > CURRENT_DATE) AND deleted_at IS NULL")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, employeeId);
                    closedShifts = ps.executeUpdate();
                }
            } else if ("EmployeeTransferred".equals(eventType) || "EmployeeAssignmentChanged".equals(eventType)) {
                UUID newApprover = resolveRegularizationApprover(conn, ctx.getTenantId(), employeeId, LocalDate.now());
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.attendance_regularizations SET assigned_approver_id = ?, updated_at = now() " +
                        "WHERE tenant_id = ? AND employee_id = ? AND status = 'PENDING_APPROVAL' AND deleted_at IS NULL")) {
                    ps.setObject(1, newApprover);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, employeeId);
                    reroutedRegs = ps.executeUpdate();
                }
            }

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("eventId", eventId);
            res.put("eventType", eventType);
            res.put("closedShiftAssignments", closedShifts);
            res.put("reroutedRegularizations", reroutedRegs);
            saveIdempotentResponse(conn, ctx, eventId, "POST", "/integrations/hrm01/events", 200, res);
            return res;
        });
    }

    public Map<String, Object> handleHrm02Event(Hrm03SecurityContext ctx, Map<String, Object> body) throws SQLException {
        String eventId = requireStr(body, "eventId", "HRM03_EVENT_ID_REQUIRED");
        String eventType = requireStr(body, "eventType", "HRM03_EVENT_TYPE_REQUIRED");
        UUID employeeId = parseUuid(requireStr(body, "employeeId", "HRM03_EMPLOYEE_REQUIRED"), "employeeId");
        LocalDate fromDate = LocalDate.parse(requireStr(body, "fromDate", "HRM03_FROM_DATE_REQUIRED"));
        LocalDate toDate = LocalDate.parse(requireStr(body, "toDate", "HRM03_TO_DATE_REQUIRED"));
        UUID leaveAppId = parseOptionalUuid(JsonUtil.str(body, "applicationId"));

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> cached = findIdempotentResponse(conn, ctx.getTenantId(), eventId, "POST", "/integrations/hrm02/events");
            if (cached != null) return cached;

            int updatedDays = 0;
            if ("LeaveApplicationApproved".equals(eventType)) {
                for (LocalDate d = fromDate; !d.isAfter(toDate); d = d.plusDays(1)) {
                    DailyRecordRow day = loadOrCreateDailyRecord(conn, ctx, employeeId, d, resolveShiftAndPolicy(conn, ctx.getTenantId(), employeeId, d));
                    boolean hasPunch = day.firstIn != null;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.attendance_days SET status = CASE WHEN ? THEN status ELSE 'ON_LEAVE' END, " +
                            "leave_application_id = ?, leave_attendance_conflict = ?, updated_at = now() WHERE tenant_id = ? AND id = ?")) {
                        ps.setBoolean(1, hasPunch);
                        ps.setObject(2, leaveAppId);
                        ps.setBoolean(3, hasPunch);
                        ps.setObject(4, ctx.getTenantId());
                        ps.setObject(5, day.id);
                        updatedDays += ps.executeUpdate();
                    }
                }
            } else if ("LeaveApplicationCancelled".equals(eventType) || "LeaveApplicationWithdrawn".equals(eventType) || "LeaveApplicationModified".equals(eventType)) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.attendance_days SET status = CASE WHEN status = 'ON_LEAVE' THEN 'SCHEDULED' ELSE status END, " +
                        "leave_attendance_conflict = false, updated_at = now() " +
                        "WHERE tenant_id = ? AND employee_id = ? AND attendance_date >= ? AND attendance_date <= ? AND deleted_at IS NULL")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, employeeId);
                    ps.setDate(3, Date.valueOf(fromDate));
                    ps.setDate(4, Date.valueOf(toDate));
                    updatedDays = ps.executeUpdate();
                }
            }

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("eventId", eventId);
            res.put("eventType", eventType);
            res.put("updatedDays", updatedDays);
            saveIdempotentResponse(conn, ctx, eventId, "POST", "/integrations/hrm02/events", 200, res);
            return res;
        });
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void verifyActiveEmployee(Hrm03SecurityContext ctx, UUID employeeId) {
        try {
            Hrm01Client.EmployeeContext emp = hrm01Client.getEmployeeContext(ctx, employeeId);
            if (emp == null || !emp.isActive()) {
                throw new ProblemJson.ApiException(422, "HRM03_EMPLOYEE_INACTIVE", "Unprocessable Entity",
                        "Employee is not active in HRM-01.");
            }
        } catch (Hrm01Client.Hrm01UnavailableException ex) {
            throw new ProblemJson.ApiException(503, "HRM03_HRM01_UNAVAILABLE", "Service Unavailable",
                    "Cannot verify active employee status: HRM-01 is unavailable.");
        }
    }

    private UUID resolveOwnEmployeeId(Connection conn, UUID tenantId, UUID userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT e.id FROM hrm.employees e JOIN iam.user_profiles up ON up.person_id = e.person_id AND up.tenant_id = e.tenant_id " +
                "WHERE e.tenant_id = ? AND up.id = ? AND e.deleted_at IS NULL AND up.deleted_at IS NULL LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? (UUID) rs.getObject(1) : null;
            }
        }
    }

    private UUID lookupEmployeeDepartment(Connection conn, UUID tenantId, UUID employeeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT department_id FROM hrm.employee_assignments WHERE tenant_id = ? AND employee_id = ? AND deleted_at IS NULL ORDER BY effective_from DESC LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, employeeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? (UUID) rs.getObject(1) : null;
            }
        }
    }

    private UUID resolveRegularizationApprover(Connection conn, UUID tenantId, UUID employeeId, LocalDate onDate) throws SQLException {
        UUID deptId = lookupEmployeeDepartment(conn, tenantId, employeeId);
        // Check if employee is HOD/HR_MANAGER/HR_OFFICER -> Principal (R05); else HOD (R08) -> delegate -> Principal (R05)
        String empRole = null;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT r.code FROM hrm.employees e JOIN iam.user_profiles up ON up.person_id = e.person_id JOIN iam.role_assignments ra ON ra.user_id = up.id JOIN iam.roles r ON r.id = ra.role_id " +
                "WHERE e.tenant_id = ? AND e.id = ? AND ra.deleted_at IS NULL LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, employeeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) empRole = rs.getString("code");
            }
        }
        boolean routeToPrincipal = deptId == null || "HOD".equals(empRole) || "HR_MANAGER".equals(empRole) || "HR_OFFICER".equals(empRole);
        if (!routeToPrincipal) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT delegate_id FROM hrm.attendance_delegations WHERE tenant_id = ? AND scope_type = 'DEPARTMENT' AND scope_ref_id = ? AND revoked_at IS NULL AND valid_from <= ? AND valid_to >= ? LIMIT 1")) {
                ps.setObject(1, tenantId);
                ps.setObject(2, deptId);
                ps.setDate(3, Date.valueOf(onDate));
                ps.setDate(4, Date.valueOf(onDate));
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return (UUID) rs.getObject(1);
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT ra.user_id FROM iam.role_assignments ra JOIN iam.roles r ON r.id = ra.role_id " +
                    "WHERE ra.tenant_id = ? AND r.code = 'HOD' AND ra.department_id = ? AND ra.deleted_at IS NULL LIMIT 1")) {
                ps.setObject(1, tenantId);
                ps.setObject(2, deptId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return (UUID) rs.getObject(1);
                }
            }
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT ra.user_id FROM iam.role_assignments ra JOIN iam.roles r ON r.id = ra.role_id " +
                "WHERE ra.tenant_id = ? AND r.code = 'PRINCIPAL' AND ra.deleted_at IS NULL LIMIT 1")) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return (UUID) rs.getObject(1);
            }
        }
        return null;
    }

    private ShiftPolicyContext resolveShiftAndPolicy(Connection conn, UUID tenantId, UUID employeeId, LocalDate date) throws SQLException {
        ShiftPolicyContext ctx = new ShiftPolicyContext();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT s.id, s.start_time, s.end_time, s.break_minutes, s.grace_minutes, s.is_night_shift, s.cross_midnight_cutoff_time " +
                "FROM hrm.shift_assignments sa JOIN hrm.shifts s ON s.id = sa.shift_id " +
                "WHERE sa.tenant_id = ? AND sa.employee_id = ? AND sa.deleted_at IS NULL AND sa.valid_from <= ? AND COALESCE(sa.valid_to, '9999-12-31'::date) >= ? " +
                "ORDER BY sa.is_primary DESC, sa.valid_from DESC LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, employeeId);
            ps.setDate(3, Date.valueOf(date));
            ps.setDate(4, Date.valueOf(date));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    ctx.shiftId = (UUID) rs.getObject("id");
                    ctx.shiftStart = rs.getTime("start_time").toLocalTime();
                    ctx.shiftEnd = rs.getTime("end_time").toLocalTime();
                    ctx.breakMinutes = rs.getInt("break_minutes");
                    ctx.graceMinutes = rs.getInt("grace_minutes");
                    ctx.isNightShift = rs.getBoolean("is_night_shift");
                    Time ct = rs.getTime("cross_midnight_cutoff_time");
                    if (ct != null) ctx.cutoffTime = ct.toLocalTime();
                }
            }
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT pv.id, pv.grace_minutes, pv.late_after_minutes, pv.early_departure_minutes, pv.half_day_minutes, pv.full_day_minutes, pv.overtime_eligible, pv.overtime_after_minutes, pv.backdate_window_days " +
                "FROM hrm.attendance_policies p JOIN hrm.attendance_policy_versions pv ON pv.id = p.current_version_id " +
                "WHERE p.tenant_id = ? AND p.is_active = true AND p.deleted_at IS NULL AND pv.effective_from <= ? " +
                "ORDER BY p.priority ASC, pv.version_number DESC LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setDate(2, Date.valueOf(date));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    ctx.policyVersionId = (UUID) rs.getObject("id");
                    ctx.graceMinutes = rs.getInt("grace_minutes");
                    ctx.lateAfterMinutes = rs.getInt("late_after_minutes");
                    ctx.earlyDepartureMinutes = rs.getInt("early_departure_minutes");
                    ctx.halfDayMinutes = rs.getInt("half_day_minutes");
                    ctx.fullDayMinutes = rs.getInt("full_day_minutes");
                    ctx.overtimeEligible = rs.getBoolean("overtime_eligible");
                    ctx.overtimeAfterMinutes = rs.getInt("overtime_after_minutes");
                    ctx.backdateWindowDays = rs.getInt("backdate_window_days");
                }
            }
        }
        return ctx;
    }

    private DailyRecordRow findDailyRecord(Connection conn, UUID tenantId, UUID employeeId, LocalDate date) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, status, lifecycle_state, first_in, last_out, leave_application_id, is_regularized, row_version " +
                "FROM hrm.attendance_days WHERE tenant_id = ? AND employee_id = ? AND attendance_date = ? AND deleted_at IS NULL LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, employeeId);
            ps.setDate(3, Date.valueOf(date));
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                DailyRecordRow r = new DailyRecordRow();
                r.id = (UUID) rs.getObject("id");
                r.status = rs.getString("status");
                r.lifecycleState = rs.getString("lifecycle_state");
                Timestamp fi = rs.getTimestamp("first_in");
                Timestamp lo = rs.getTimestamp("last_out");
                r.firstIn = fi != null ? fi.toInstant() : null;
                r.lastOut = lo != null ? lo.toInstant() : null;
                r.leaveApplicationId = (UUID) rs.getObject("leave_application_id");
                r.isRegularized = rs.getBoolean("is_regularized");
                r.rowVersion = rs.getInt("row_version");
                return r;
            }
        }
    }

    private DailyRecordRow loadOrCreateDailyRecord(Connection conn, Hrm03SecurityContext ctx, UUID employeeId, LocalDate date, ShiftPolicyContext sp) throws SQLException {
        DailyRecordRow existing = findDailyRecord(conn, ctx.getTenantId(), employeeId, date);
        if (existing != null) return existing;
        UUID id = UUID.randomUUID();
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.attendance_days (id, tenant_id, employee_id, attendance_date, shift_id, policy_version_id, status, lifecycle_state, created_by) " +
                "VALUES (?, ?, ?, ?, ?, ?, 'SCHEDULED', 'SCHEDULED', ?)")) {
            ps.setObject(1, id);
            ps.setObject(2, ctx.getTenantId());
            ps.setObject(3, employeeId);
            ps.setDate(4, Date.valueOf(date));
            ps.setObject(5, sp.shiftId);
            ps.setObject(6, sp.policyVersionId);
            ps.setObject(7, ctx.getUserId());
            ps.executeUpdate();
        }
        DailyRecordRow r = new DailyRecordRow();
        r.id = id;
        r.status = "SCHEDULED";
        r.lifecycleState = "SCHEDULED";
        r.rowVersion = 1;
        return r;
    }

    private List<AttendanceCalculationEngine.PunchPair> loadPunchPairs(Connection conn, UUID tenantId, UUID dayId) throws SQLException {
        List<AttendanceCalculationEngine.PunchPair> pairs = new ArrayList<>();
        Instant openIn = null;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT punch_type, punched_at FROM hrm.attendance_punches WHERE tenant_id = ? AND attendance_day_id = ? ORDER BY punched_at ASC")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, dayId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String pt = rs.getString("punch_type");
                    Instant ts = rs.getTimestamp("punched_at").toInstant();
                    if ("IN".equals(pt)) {
                        if (openIn != null) pairs.add(new AttendanceCalculationEngine.PunchPair(openIn, null));
                        openIn = ts;
                    } else if ("OUT".equals(pt)) {
                        pairs.add(new AttendanceCalculationEngine.PunchPair(openIn, ts));
                        openIn = null;
                    }
                }
            }
        }
        if (openIn != null) pairs.add(new AttendanceCalculationEngine.PunchPair(openIn, null));
        return pairs;
    }

    private RegRow loadRegularization(Connection conn, UUID tenantId, UUID regId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, employee_id, attendance_date, request_type, requested_in, requested_out, status, proposed_status, row_version " +
                "FROM hrm.attendance_regularizations WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, regId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ProblemJson.ApiException(404, "HRM03_REGULARIZATION_NOT_FOUND", "Not Found", "Regularization not found.");
                }
                RegRow r = new RegRow();
                r.id = (UUID) rs.getObject("id");
                r.employeeId = (UUID) rs.getObject("employee_id");
                r.attendanceDate = rs.getDate("attendance_date").toLocalDate();
                r.requestType = rs.getString("request_type");
                Timestamp ri = rs.getTimestamp("requested_in");
                Timestamp ro = rs.getTimestamp("requested_out");
                r.requestedIn = ri != null ? ri.toInstant() : null;
                r.requestedOut = ro != null ? ro.toInstant() : null;
                r.status = rs.getString("status");
                r.proposedStatus = rs.getString("proposed_status");
                r.rowVersion = rs.getInt("row_version");
                return r;
            }
        }
    }

    private void updateRegStatus(Connection conn, Hrm03SecurityContext ctx, RegRow reg, String newStatus) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE hrm.attendance_regularizations SET status = ?, decided_at = now(), updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE tenant_id = ? AND id = ? AND row_version = ?")) {
            ps.setString(1, newStatus);
            ps.setObject(2, ctx.getUserId());
            ps.setObject(3, ctx.getTenantId());
            ps.setObject(4, reg.id);
            ps.setInt(5, reg.rowVersion);
            if (ps.executeUpdate() == 0) {
                throw new ProblemJson.ApiException(409, "HRM03_CONCURRENT_MODIFICATION", "Conflict", "Concurrent modification.");
            }
        }
    }

    private void insertApprovalRow(Connection conn, Hrm03SecurityContext ctx, UUID regId, String decision,
                                   UUID delegationId, String externalRef, String remarks) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.attendance_regularization_approvals (id, tenant_id, regularization_id, decision, approved_by_actor_id, delegation_id, external_approval_ref, remarks) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setObject(1, UUID.randomUUID());
            ps.setObject(2, ctx.getTenantId());
            ps.setObject(3, regId);
            ps.setString(4, decision);
            ps.setObject(5, ctx.getUserId());
            ps.setObject(6, delegationId);
            ps.setString(7, externalRef);
            ps.setString(8, remarks);
            ps.executeUpdate();
        }
    }

    private UUID insertAdjustment(Connection conn, Hrm03SecurityContext ctx, UUID dayId, UUID empId, UUID regId,
                                  String adjType, String reasonCode, String beforeJson, String afterJson) throws SQLException {
        UUID id = UUID.randomUUID();
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.attendance_adjustments (id, tenant_id, attendance_day_id, employee_id, regularization_id, adjustment_type, reason_code, before_state, after_state, actor_id, correlation_id) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?)")) {
            ps.setObject(1, id);
            ps.setObject(2, ctx.getTenantId());
            ps.setObject(3, dayId);
            ps.setObject(4, empId);
            ps.setObject(5, regId);
            ps.setString(6, adjType);
            ps.setString(7, reasonCode);
            ps.setString(8, beforeJson);
            ps.setString(9, afterJson);
            ps.setObject(10, ctx.getUserId());
            ps.setString(11, ctx.getCorrelationId());
            ps.executeUpdate();
        }
        return id;
    }

    private void persistOutbox(Connection conn, Hrm03SecurityContext ctx, String aggType, UUID aggId, String eventType, Map<String, Object> payload) throws SQLException {
        OutboxHeaders headers = OutboxHeaders.builder()
                .correlationId(ctx.getCorrelationId())
                .actorId(ctx.getUserId().toString())
                .build();
        OutboxEvent ev = OutboxEvent.builder()
                .tenantId(ctx.getTenantId())
                .service(SERVICE_NAME)
                .aggregateType(aggType)
                .aggregateId(aggId)
                .eventType(eventType)
                .payload(JsonUtil.toJson(payload))
                .headers(headers)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        outboxRepo.save(conn, ev);
    }

    private void writeHistory(Connection conn, Hrm03SecurityContext ctx, String entityType, UUID entityId,
                              String fromState, String toState, String action, String note) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.attendance_history (id, tenant_id, entity_type, entity_id, from_state, to_state, action, actor_id, note, correlation_id) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setObject(1, UUID.randomUUID());
            ps.setObject(2, ctx.getTenantId());
            ps.setString(3, entityType);
            ps.setObject(4, entityId);
            ps.setString(5, fromState);
            ps.setString(6, toState);
            ps.setString(7, action);
            ps.setObject(8, ctx.getUserId());
            ps.setString(9, SecurityMasker.mask(note));
            ps.setString(10, ctx.getCorrelationId());
            ps.executeUpdate();
        }
    }

    private void writeAudit(Connection conn, Hrm03SecurityContext ctx, String action, String resourceType, UUID resourceId, String outcome) throws SQLException {
        try {
            AuditRecord rec = AuditRecord.builder()
                    .tenantId(ctx.getTenantId())
                    .collegeId(ctx.getCollegeId())
                    .action(action)
                    .principalId(ctx.getUserId())
                    .principalType(ctx.getRoleCode())
                    .resourceType(resourceType)
                    .resourceId(resourceId)
                    .status(outcome)
                    .severity("INFO")
                    .correlationId(ctx.getCorrelationId())
                    .build();
            auditRepo.appendAuditEvent(conn, rec);
        } catch (Exception ex) {
            logger.warn("Audit write skipped/failed safely [action={}, correlationId={}]: {}", action, ctx.getCorrelationId(), ex.getMessage());
        }
    }

    private Map<String, Object> findIdempotentResponse(Connection conn, UUID tenantId, String key, String method, String path) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT response_body::text FROM hrm.attendance_idempotency_keys WHERE tenant_id = ? AND idempotency_key = ? AND request_method = ? AND request_path = ? AND expires_at > now()")) {
            ps.setObject(1, tenantId);
            ps.setString(2, key);
            ps.setString(3, method);
            ps.setString(4, path);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return JsonUtil.parseObject(rs.getString(1));
            }
        }
        return null;
    }

    private void saveIdempotentResponse(Connection conn, Hrm03SecurityContext ctx, String key, String method, String path, int status, Map<String, Object> body) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.attendance_idempotency_keys (id, tenant_id, idempotency_key, actor_id, request_method, request_path, request_hash, response_status, response_body) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb) ON CONFLICT (tenant_id, idempotency_key, request_method, request_path) DO NOTHING")) {
            ps.setObject(1, UUID.randomUUID());
            ps.setObject(2, ctx.getTenantId());
            ps.setString(3, key);
            ps.setObject(4, ctx.getUserId());
            ps.setString(5, method);
            ps.setString(6, path);
            ps.setString(7, sha256(method + ":" + path));
            ps.setInt(8, status);
            ps.setString(9, JsonUtil.toJson(body));
            ps.executeUpdate();
        }
    }

    private static void requireHrManager(Hrm03SecurityContext ctx, String msg) {
        if (!ctx.isHrManager()) throw new ProblemJson.ApiException(403, "HRM03_HR_MANAGER_REQUIRED", "Forbidden", msg);
    }

    private static void requireHrOperator(Hrm03SecurityContext ctx, String msg) {
        if (!ctx.isHrOperator()) throw new ProblemJson.ApiException(403, "HRM03_HR_OPERATOR_REQUIRED", "Forbidden", msg);
    }

    private static Map<String, Object> wrapItems(List<Map<String, Object>> items) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("items", items);
        m.put("count", items.size());
        return m;
    }

    private static Map<String, Object> statusRes(UUID id, String status, int rowVersion) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id.toString());
        m.put("status", status);
        m.put("rowVersion", rowVersion);
        return m;
    }

    private static String requireStr(Map<String, Object> m, String key, String code) {
        String v = JsonUtil.str(m, key);
        if (v == null || v.isEmpty()) throw new ProblemJson.ApiException(400, code, "Bad Request", "Missing required field: " + key);
        return v;
    }

    private static String optStr(Map<String, Object> m, String key, String def) {
        String v = JsonUtil.str(m, key);
        return (v == null || v.isEmpty()) ? def : v;
    }

    private static int optInt(Map<String, Object> m, String key, int def) {
        Integer v = JsonUtil.integer(m, key);
        return v == null ? def : v;
    }

    private static UUID parseUuid(String raw, String field) {
        try { return UUID.fromString(raw.trim()); }
        catch (Exception e) { throw new ProblemJson.ApiException(400, "HRM03_INVALID_UUID", "Bad Request", "Invalid UUID for " + field); }
    }

    private static UUID parseOptionalUuid(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        try { return UUID.fromString(raw.trim()); } catch (Exception e) { return null; }
    }

    private static String sha256(String input) {
        try {
            byte[] dig = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : dig) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }

    private static final class ShiftPolicyContext {
        UUID shiftId;
        LocalTime shiftStart = LocalTime.of(9, 0);
        LocalTime shiftEnd = LocalTime.of(17, 0);
        int breakMinutes = 60;
        int graceMinutes = 15;
        boolean isNightShift = false;
        LocalTime cutoffTime = null;
        UUID policyVersionId;
        int lateAfterMinutes = 15;
        int earlyDepartureMinutes = 15;
        int halfDayMinutes = 240;
        int fullDayMinutes = 480;
        boolean overtimeEligible = false;
        int overtimeAfterMinutes = 480;
        int backdateWindowDays = 7;
        ZoneId zone = ZoneId.of("Asia/Kolkata");
    }

    private static final class DailyRecordRow {
        UUID id;
        String status;
        String lifecycleState;
        Instant firstIn;
        Instant lastOut;
        UUID leaveApplicationId;
        boolean isRegularized;
        int rowVersion;
    }

    private static final class RegRow {
        UUID id;
        UUID employeeId;
        LocalDate attendanceDate;
        String requestType;
        Instant requestedIn;
        Instant requestedOut;
        String status;
        String proposedStatus;
        int rowVersion;
    }
}
