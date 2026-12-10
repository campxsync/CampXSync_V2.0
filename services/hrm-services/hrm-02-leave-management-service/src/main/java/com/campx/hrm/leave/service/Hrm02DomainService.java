package com.campx.hrm.leave.service;

import com.campx.hrm.leave.domain.LeaveCalculationEngine;
import com.campx.hrm.leave.integration.Hrm01Client;
import com.campx.hrm.leave.integration.NotificationAdapter;
import com.campx.hrm.leave.persistence.Hrm02Database;
import com.campx.hrm.leave.security.Hrm02SecurityContext;
import com.campx.hrm.leave.util.JsonUtil;
import com.campx.hrm.leave.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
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
import java.sql.Timestamp;
import java.sql.Types;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Authoritative HRM-02 Leave Management Domain Service (Slices S0-S6).
 * Enforces RBAC/ABAC, SoD, delegation invariants, policy versioning,
 * pessimistic balance locking, immutable ledger/history, Shared Audit, and sys.outbox_events.
 */
public class Hrm02DomainService {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm02DomainService.class);
    public static final int MAX_PAGE_SIZE = 100;
    public static final int MAX_BATCH_SIZE = 100;

    private final Hrm02Database db;
    private final Hrm01Client hrm01Client;
    private final NotificationAdapter notificationAdapter;
    private final PostgresAuditRepository auditRepo = new PostgresAuditRepository();
    private final PostgresOutboxRepository outboxRepo = new PostgresOutboxRepository();

    public Hrm02DomainService(Hrm02Database db, Hrm01Client hrm01Client, NotificationAdapter notificationAdapter) {
        this.db = db;
        this.hrm01Client = hrm01Client;
        this.notificationAdapter = notificationAdapter;
    }

    // =========================================================================
    // S1: Leave Types, Policies, Versions & Holiday Calendars
    // =========================================================================

    public Map<String, Object> listLeaveTypes(Hrm02SecurityContext ctx) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, code, name, is_paid, is_encashable, requires_document, gender_restriction, unit, " +
                    "is_active, half_day_enabled, attachment_threshold_days, is_duty_leave, row_version " +
                    "FROM hrm.leave_types WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY code ASC")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) items.add(mapLeaveType(rs));
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> createLeaveType(Hrm02SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may configure leave types.");
        String code = requireStr(body, "code", "HRM02_CODE_REQUIRED");
        String name = requireStr(body, "name", "HRM02_NAME_REQUIRED");
        boolean isPaid = boolOr(body, "isPaid", true);
        boolean isEncashable = boolOr(body, "isEncashable", false);
        boolean requiresDoc = boolOr(body, "requiresDocument", false);
        String genderRestr = JsonUtil.str(body, "genderRestriction");
        String unit = firstNonBlank(JsonUtil.str(body, "unit"), "DAY");
        boolean halfDayEnabled = boolOr(body, "halfDayEnabled", true);
        Double attachThresh = JsonUtil.dbl(body, "attachmentThresholdDays");
        boolean isDuty = boolOr(body, "isDutyLeave", false);

        return db.withTenantTransaction(ctx, conn -> {
            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.leave_types (id, tenant_id, code, name, is_paid, is_encashable, requires_document, " +
                    "gender_restriction, unit, is_active, half_day_enabled, attachment_threshold_days, is_duty_leave, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, true, ?, ?, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                ps.setString(3, code.toUpperCase(Locale.ROOT));
                ps.setString(4, name);
                ps.setBoolean(5, isPaid);
                ps.setBoolean(6, isEncashable);
                ps.setBoolean(7, requiresDoc);
                if (genderRestr != null) ps.setString(8, genderRestr); else ps.setNull(8, Types.VARCHAR);
                ps.setString(9, unit);
                ps.setBoolean(10, halfDayEnabled);
                if (attachThresh != null) ps.setDouble(11, attachThresh); else ps.setNull(11, Types.NUMERIC);
                ps.setBoolean(12, isDuty);
                ps.setObject(13, ctx.getUserId());
                ps.executeUpdate();
            } catch (SQLException ex) {
                if ("23505".equals(ex.getSQLState())) {
                    throw new ProblemJson.ApiException(409, "HRM02_DUPLICATE_LEAVE_TYPE", "Conflict",
                            "Leave type code already exists: " + code);
                }
                throw ex;
            }
            recordAudit(conn, ctx, ctx.getCollegeId(), "HRM02_LEAVE_TYPE_CREATED", "LEAVE_TYPE", id, "{\"code\":\"" + code + "\"}");
            return getLeaveTypeById(conn, ctx.getTenantId(), id);
        });
    }

    public Map<String, Object> updateLeaveType(Hrm02SecurityContext ctx, UUID id, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may update leave types.");
        Integer expectedVer = JsonUtil.integer(body, "rowVersion");
        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> existing = getLeaveTypeById(conn, ctx.getTenantId(), id);
            if (existing == null) throw new ProblemJson.ApiException(404, "HRM02_NOT_FOUND", "Not Found", "Leave type not found.");
            if (expectedVer != null && !expectedVer.equals(existing.get("rowVersion"))) {
                throw new ProblemJson.ApiException(409, "HRM02_STALE_VERSION", "Conflict", "Stale rowVersion on leave type.");
            }
            String name = firstNonBlank(JsonUtil.str(body, "name"), (String) existing.get("name"));
            boolean isActive = body.containsKey("isActive") ? boolOr(body, "isActive", true) : (Boolean) existing.get("isActive");
            boolean halfDay = body.containsKey("halfDayEnabled") ? boolOr(body, "halfDayEnabled", true) : (Boolean) existing.get("halfDayEnabled");
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.leave_types SET name = ?, is_active = ?, half_day_enabled = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE id = ? AND tenant_id = ?")) {
                ps.setString(1, name);
                ps.setBoolean(2, isActive);
                ps.setBoolean(3, halfDay);
                ps.setObject(4, ctx.getUserId());
                ps.setObject(5, id);
                ps.setObject(6, ctx.getTenantId());
                ps.executeUpdate();
            }
            recordAudit(conn, ctx, ctx.getCollegeId(), "HRM02_LEAVE_TYPE_UPDATED", "LEAVE_TYPE", id, "{}");
            return getLeaveTypeById(conn, ctx.getTenantId(), id);
        });
    }

    public Map<String, Object> listPolicies(Hrm02SecurityContext ctx) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT p.id, p.leave_type_id, p.name, p.applies_to::text, p.annual_quota, p.accrual_type, " +
                    "p.carry_forward_limit, p.max_consecutive_days, p.min_notice_days, p.sandwich_rule, " +
                    "p.effective_from, p.effective_to, p.is_active, p.current_version_id, p.allow_negative_balance, " +
                    "p.allow_lwp_fallback, p.allow_overlap, p.backdate_limit_days, p.blackout_windows::text, p.row_version, " +
                    "lt.code AS leave_type_code, lt.name AS leave_type_name " +
                    "FROM hrm.leave_policies p JOIN hrm.leave_types lt ON lt.id = p.leave_type_id " +
                    "WHERE p.tenant_id = ? AND p.deleted_at IS NULL ORDER BY p.created_at DESC")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) items.add(mapPolicy(rs));
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> createPolicy(Hrm02SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may create leave policies.");
        UUID leaveTypeId = requireUuid(body, "leaveTypeId", "HRM02_LEAVE_TYPE_REQUIRED");
        String name = requireStr(body, "name", "HRM02_NAME_REQUIRED");
        LocalDate effFrom = LocalDate.parse(firstNonBlank(JsonUtil.str(body, "effectiveFrom"), LocalDate.now().toString()));
        double annualQuota = dblOr(body, "annualQuota", 12.0);
        String accrualType = firstNonBlank(JsonUtil.str(body, "accrualType"), "YEARLY");
        double carryFwd = dblOr(body, "carryForwardLimit", 0.0);
        Double maxConsec = JsonUtil.dbl(body, "maxConsecutiveDays");
        Integer minNotice = JsonUtil.integer(body, "minNoticeDays");
        boolean sandwich = boolOr(body, "sandwichRule", false);
        boolean allowNeg = boolOr(body, "allowNegativeBalance", false);
        boolean allowLwp = boolOr(body, "allowLwpFallback", false);
        boolean allowOverlap = boolOr(body, "allowOverlap", false);
        int backdateLimit = intOr(body, "backdateLimitDays", 0);
        boolean probationEligible = boolOr(body, "probationEligible", false);
        String appliesToJson = body.containsKey("appliesTo") ? JsonUtil.toJson(body.get("appliesTo")) : "{}";
        String blackoutJson = body.containsKey("blackoutWindows") ? JsonUtil.toJson(body.get("blackoutWindows")) : "[]";

        return db.withTenantTransaction(ctx, conn -> {
            UUID policyId = UUID.randomUUID();
            UUID versionId = UUID.randomUUID();
            UUID ruleId = UUID.randomUUID();

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.leave_policies (id, tenant_id, leave_type_id, name, applies_to, annual_quota, accrual_type, " +
                    "carry_forward_limit, max_consecutive_days, min_notice_days, sandwich_rule, effective_from, is_active, " +
                    "current_version_id, allow_negative_balance, allow_lwp_fallback, allow_overlap, backdate_limit_days, blackout_windows, created_by) " +
                    "VALUES (?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?, ?, true, ?, ?, ?, ?, ?, ?::jsonb, ?)")) {
                ps.setObject(1, policyId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, leaveTypeId);
                ps.setString(4, name);
                ps.setString(5, appliesToJson);
                ps.setDouble(6, annualQuota);
                ps.setString(7, accrualType);
                ps.setDouble(8, carryFwd);
                if (maxConsec != null) ps.setDouble(9, maxConsec); else ps.setNull(9, Types.NUMERIC);
                if (minNotice != null) ps.setInt(10, minNotice); else ps.setNull(10, Types.INTEGER);
                ps.setBoolean(11, sandwich);
                ps.setDate(12, Date.valueOf(effFrom));
                ps.setObject(13, versionId);
                ps.setBoolean(14, allowNeg);
                ps.setBoolean(15, allowLwp);
                ps.setBoolean(16, allowOverlap);
                ps.setInt(17, backdateLimit);
                ps.setString(18, blackoutJson);
                ps.setObject(19, ctx.getUserId());
                ps.executeUpdate();
            }

            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("policyId", policyId.toString());
            snapshot.put("versionNumber", 1);
            snapshot.put("annualQuota", annualQuota);
            snapshot.put("sandwichRule", sandwich);
            snapshot.put("allowNegativeBalance", allowNeg);
            snapshot.put("allowLwpFallback", allowLwp);
            snapshot.put("probationEligible", probationEligible);
            insertPolicyVersionAndRule(conn, ctx, policyId, versionId, ruleId, 1, JsonUtil.toJson(snapshot),
                    effFrom, accrualType, annualQuota, probationEligible, carryFwd);

            recordAudit(conn, ctx, ctx.getCollegeId(), "HRM02_POLICY_CREATED", "LEAVE_POLICY", policyId, "{\"version\":1}");
            return loadPolicyById(conn, ctx.getTenantId(), policyId);
        });
    }

    public Map<String, Object> publishPolicyVersion(Hrm02SecurityContext ctx, UUID policyId, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may publish new policy versions.");
        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> policy = loadPolicyById(conn, ctx.getTenantId(), policyId);
            if (policy == null) throw new ProblemJson.ApiException(404, "HRM02_POLICY_NOT_FOUND", "Not Found", "Policy not found.");

            int nextVer = 1;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COALESCE(MAX(version_number), 0) + 1 FROM hrm.leave_policy_versions WHERE tenant_id = ? AND policy_id = ?")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, policyId);
                try (ResultSet rs = ps.executeQuery()) { if (rs.next()) nextVer = rs.getInt(1); }
            }

            UUID versionId = UUID.randomUUID();
            UUID ruleId = UUID.randomUUID();
            LocalDate effFrom = LocalDate.parse(firstNonBlank(JsonUtil.str(body, "effectiveFrom"), LocalDate.now().toString()));
            double annualQuota = body.containsKey("annualQuota") ? dblOr(body, "annualQuota", 12.0) : ((Number) policy.get("annualQuota")).doubleValue();
            double carryFwd = body.containsKey("carryForwardLimit") ? dblOr(body, "carryForwardLimit", 0.0) : ((Number) policy.get("carryForwardLimit")).doubleValue();
            boolean sandwich = body.containsKey("sandwichRule") ? boolOr(body, "sandwichRule", false) : (Boolean) policy.get("sandwichRule");
            boolean probationEligible = boolOr(body, "probationEligible", false);

            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("policyId", policyId.toString());
            snapshot.put("versionNumber", nextVer);
            snapshot.put("annualQuota", annualQuota);
            snapshot.put("sandwichRule", sandwich);
            snapshot.put("probationEligible", probationEligible);

            insertPolicyVersionAndRule(conn, ctx, policyId, versionId, ruleId, nextVer, JsonUtil.toJson(snapshot),
                    effFrom, (String) policy.get("accrualType"), annualQuota, probationEligible, carryFwd);

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.leave_policies SET current_version_id = ?, annual_quota = ?, carry_forward_limit = ?, sandwich_rule = ?, " +
                    "updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE id = ? AND tenant_id = ?")) {
                ps.setObject(1, versionId);
                ps.setDouble(2, annualQuota);
                ps.setDouble(3, carryFwd);
                ps.setBoolean(4, sandwich);
                ps.setObject(5, ctx.getUserId());
                ps.setObject(6, policyId);
                ps.setObject(7, ctx.getTenantId());
                ps.executeUpdate();
            }

            recordAudit(conn, ctx, ctx.getCollegeId(), "HRM02_POLICY_VERSION_PUBLISHED", "LEAVE_POLICY", policyId,
                    "{\"version\":" + nextVer + ",\"versionId\":\"" + versionId + "\"}");
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("policyId", policyId.toString());
            out.put("versionId", versionId.toString());
            out.put("versionNumber", nextVer);
            out.put("effectiveFrom", effFrom.toString());
            return out;
        });
    }

    public Map<String, Object> listPolicyVersions(Hrm02SecurityContext ctx, UUID policyId) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, policy_id, version_number, rules_snapshot::text, effective_from, effective_to, published_at " +
                    "FROM hrm.leave_policy_versions WHERE tenant_id = ? AND policy_id = ? ORDER BY version_number DESC")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, policyId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getString("id"));
                        m.put("policyId", rs.getString("policy_id"));
                        m.put("versionNumber", rs.getInt("version_number"));
                        m.put("rulesSnapshot", JsonUtil.parseObject(rs.getString("rules_snapshot")));
                        m.put("effectiveFrom", rs.getString("effective_from"));
                        m.put("effectiveTo", rs.getString("effective_to"));
                        m.put("publishedAt", rs.getString("published_at"));
                        items.add(m);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> listHolidays(Hrm02SecurityContext ctx, Integer year) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            StringBuilder sql = new StringBuilder(
                    "SELECT id, college_id, calendar_year, holiday_date, title, holiday_type, weekly_off_days::text, is_active " +
                    "FROM hrm.holiday_calendars WHERE tenant_id = ? AND deleted_at IS NULL ");
            if (year != null) sql.append("AND calendar_year = ? ");
            sql.append("ORDER BY holiday_date ASC");
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                ps.setObject(1, ctx.getTenantId());
                if (year != null) ps.setInt(2, year);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getString("id"));
                        m.put("collegeId", rs.getString("college_id"));
                        m.put("calendarYear", rs.getInt("calendar_year"));
                        m.put("holidayDate", rs.getString("holiday_date"));
                        m.put("title", rs.getString("title"));
                        m.put("holidayType", rs.getString("holiday_type"));
                        m.put("weeklyOffDays", rs.getString("weekly_off_days"));
                        m.put("isActive", rs.getBoolean("is_active"));
                        items.add(m);
                    }
                }
            }
            Map<String, Object> out = wrapItems(items);
            out.put("isTemporary", true);
            out.put("calendarAuthority", "TEMPORARY_HRM02_UNTIL_ACD07_READY");
            return out;
        });
    }

    public Map<String, Object> createHoliday(Hrm02SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may configure holiday calendars.");
        LocalDate holDate = LocalDate.parse(requireStr(body, "holidayDate", "HRM02_HOLIDAY_DATE_REQUIRED"));
        String title = requireStr(body, "title", "HRM02_TITLE_REQUIRED");
        String holType = firstNonBlank(JsonUtil.str(body, "holidayType"), "INSTITUTIONAL");
        UUID collegeId = optUuid(JsonUtil.str(body, "collegeId"));
        if (collegeId == null) collegeId = ctx.getCollegeId();
        String weeklyOffJson = body.containsKey("weeklyOffDays") ? JsonUtil.toJson(body.get("weeklyOffDays")) : "[\"SUNDAY\"]";

        UUID finalCollegeId = collegeId;
        return db.withTenantTransaction(ctx, conn -> {
            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.holiday_calendars (id, tenant_id, college_id, calendar_year, holiday_date, title, holiday_type, weekly_off_days, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                if (finalCollegeId != null) ps.setObject(3, finalCollegeId); else ps.setNull(3, Types.OTHER);
                ps.setInt(4, holDate.getYear());
                ps.setDate(5, Date.valueOf(holDate));
                ps.setString(6, title);
                ps.setString(7, holType);
                ps.setString(8, weeklyOffJson);
                ps.setObject(9, ctx.getUserId());
                ps.executeUpdate();
            } catch (SQLException ex) {
                if ("23505".equals(ex.getSQLState())) {
                    throw new ProblemJson.ApiException(409, "HRM02_DUPLICATE_HOLIDAY", "Conflict", "Holiday already exists on " + holDate);
                }
                throw ex;
            }
            recordAudit(conn, ctx, finalCollegeId, "HRM02_HOLIDAY_CREATED", "HOLIDAY_CALENDAR", id, "{\"date\":\"" + holDate + "\"}");
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id.toString());
            m.put("holidayDate", holDate.toString());
            m.put("title", title);
            m.put("holidayType", holType);
            m.put("isTemporary", true);
            m.put("calendarAuthority", "TEMPORARY_HRM02_UNTIL_ACD07_READY");
            return m;
        });
    }

    // =========================================================================
    // S1: Entitlements, Opening Balance Import, Adjustments, Rollover & Balances
    // =========================================================================

    public Map<String, Object> allocateEntitlement(Hrm02SecurityContext ctx, Map<String, Object> body, String idemKey, String method, String path) throws SQLException {
        requireHrOperator(ctx, "Only HR Manager (R17) or HR Officer (R18) may allocate entitlements.");
        UUID empId = requireUuid(body, "employeeId", "HRM02_EMPLOYEE_REQUIRED");
        UUID leaveTypeId = requireUuid(body, "leaveTypeId", "HRM02_LEAVE_TYPE_REQUIRED");
        UUID policyId = optUuid(JsonUtil.str(body, "policyId"));
        int year = intOr(body, "year", LocalDate.now().getYear());
        double days = dblOr(body, "days", 0.0);
        if (days <= 0) throw new ProblemJson.ApiException(422, "HRM02_INVALID_DAYS", "Unprocessable Entity", "Allocated days must be > 0.");

        return db.withTenantTransaction(ctx, conn -> {
            if (idemKey != null && !idemKey.trim().isEmpty()) {
                Map<String, Object> cached = findIdempotency(conn, ctx.getTenantId(), idemKey.trim(), method, path);
                if (cached != null) return cached;
            }
            Map<String, Object> res = allocateSingleTx(conn, ctx, empId, leaveTypeId, policyId, year, days, "ALLOCATION", "Annual/manual entitlement allocation");
            if (idemKey != null && !idemKey.trim().isEmpty()) {
                saveIdempotency(conn, ctx, idemKey.trim(), method, path, JsonUtil.toJson(body), 201, res);
            }
            return res;
        });
    }

    public Map<String, Object> allocateEntitlementBulk(Hrm02SecurityContext ctx, Map<String, Object> body, String idemKey, String method, String path) throws SQLException {
        requireHrOperator(ctx, "Only HR Manager (R17) or HR Officer (R18) may run bulk entitlement allocations.");
        List<Map<String, Object>> items = JsonUtil.mapList(body, "items");
        if (items.size() > MAX_BATCH_SIZE) {
            throw new ProblemJson.ApiException(422, "HRM02_BATCH_LIMIT_EXCEEDED", "Unprocessable Entity",
                    "Maximum bulk allocation size is " + MAX_BATCH_SIZE + ".");
        }
        boolean dryRun = boolOr(body, "dryRun", false);

        return db.withTenantTransaction(ctx, conn -> {
            if (!dryRun && idemKey != null && !idemKey.trim().isEmpty()) {
                Map<String, Object> cached = findIdempotency(conn, ctx.getTenantId(), idemKey.trim(), method, path);
                if (cached != null) return cached;
            }
            List<Map<String, Object>> succeeded = new ArrayList<>();
            List<Map<String, Object>> failed = new ArrayList<>();
            for (int i = 0; i < items.size(); i++) {
                Map<String, Object> item = items.get(i);
                try {
                    UUID empId = requireUuid(item, "employeeId", "HRM02_EMPLOYEE_REQUIRED");
                    UUID ltId = requireUuid(item, "leaveTypeId", "HRM02_LEAVE_TYPE_REQUIRED");
                    UUID polId = optUuid(JsonUtil.str(item, "policyId"));
                    int year = intOr(item, "year", LocalDate.now().getYear());
                    double days = dblOr(item, "days", 0.0);
                    if (days <= 0) throw new IllegalArgumentException("days must be > 0");
                    if (dryRun) {
                        Map<String, Object> preview = new LinkedHashMap<>();
                        preview.put("index", i);
                        preview.put("employeeId", empId.toString());
                        preview.put("leaveTypeId", ltId.toString());
                        preview.put("days", days);
                        preview.put("status", "VALID");
                        succeeded.add(preview);
                    } else {
                        succeeded.add(allocateSingleTx(conn, ctx, empId, ltId, polId, year, days, "ALLOCATION", "Bulk entitlement allocation"));
                    }
                } catch (Exception ex) {
                    Map<String, Object> err = new LinkedHashMap<>();
                    err.put("index", i);
                    err.put("error", ex.getMessage());
                    failed.add(err);
                }
            }
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("dryRun", dryRun);
            res.put("totalRequested", items.size());
            res.put("succeededCount", succeeded.size());
            res.put("failedCount", failed.size());
            res.put("succeeded", succeeded);
            res.put("failed", failed);
            if (!dryRun && idemKey != null && !idemKey.trim().isEmpty()) {
                saveIdempotency(conn, ctx, idemKey.trim(), method, path, JsonUtil.toJson(body), 200, res);
            }
            return res;
        });
    }

    public Map<String, Object> openingBalanceImport(Hrm02SecurityContext ctx, Map<String, Object> body, String idemKey, String method, String path) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may execute opening-balance migration imports.");
        List<Map<String, Object>> rows = JsonUtil.mapList(body, "rows");
        if (rows.size() > MAX_BATCH_SIZE) {
            throw new ProblemJson.ApiException(422, "HRM02_BATCH_LIMIT_EXCEEDED", "Unprocessable Entity", "Max import batch size is " + MAX_BATCH_SIZE);
        }
        boolean dryRun = boolOr(body, "dryRun", false);

        return db.withTenantTransaction(ctx, conn -> {
            if (!dryRun && idemKey != null && !idemKey.trim().isEmpty()) {
                Map<String, Object> cached = findIdempotency(conn, ctx.getTenantId(), idemKey.trim(), method, path);
                if (cached != null) return cached;
            }
            double totalImportedDays = 0.0;
            List<Map<String, Object>> validRows = new ArrayList<>();
            List<Map<String, Object>> errorRows = new ArrayList<>();
            for (int i = 0; i < rows.size(); i++) {
                Map<String, Object> r = rows.get(i);
                try {
                    UUID empId = requireUuid(r, "employeeId", "HRM02_EMPLOYEE_REQUIRED");
                    UUID ltId = requireUuid(r, "leaveTypeId", "HRM02_LEAVE_TYPE_REQUIRED");
                    int year = intOr(r, "year", LocalDate.now().getYear());
                    double openingDays = dblOr(r, "openingDays", 0.0);
                    if (openingDays < 0) throw new IllegalArgumentException("openingDays must be >= 0");
                    totalImportedDays += openingDays;
                    if (!dryRun) {
                        Map<String, Object> bal = ensureAndLockBalance(conn, ctx.getTenantId(), empId, ltId, year);
                        double beforeAvail = (Double) bal.get("available");
                        java.sql.Savepoint sp = conn.setSavepoint("ob_row_" + i);
                        try {
                            insertLedgerEntry(conn, ctx, empId, ltId, null, "OPENING_BALANCE", openingDays,
                                    beforeAvail, LeaveCalculationEngine.round2(beforeAvail + openingDays),
                                    "GO_LIVE_OPENING", "Opening balance migration", null);
                            conn.releaseSavepoint(sp);
                        } catch (SQLException ex) {
                            conn.rollback(sp);
                            if ("23505".equals(ex.getSQLState())) {
                                throw new ProblemJson.ApiException(409, "HRM02_DUPLICATE_OPENING_BALANCE", "Conflict",
                                        "Opening balance already imported for this employee, leave type, and year.");
                            }
                            throw ex;
                        }
                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE hrm.employee_leave_balances SET opening_days = opening_days + ?, updated_at = now(), row_version = row_version + 1 " +
                                "WHERE id = ? AND tenant_id = ?")) {
                            ps.setDouble(1, openingDays);
                            ps.setObject(2, UUID.fromString((String) bal.get("id")));
                            ps.setObject(3, ctx.getTenantId());
                            ps.executeUpdate();
                        }
                    }
                    Map<String, Object> ok = new LinkedHashMap<>();
                    ok.put("index", i);
                    ok.put("employeeId", empId.toString());
                    ok.put("openingDays", openingDays);
                    validRows.add(ok);
                } catch (ProblemJson.ApiException ex) {
                    if (ex.getStatus() == 409 && rows.size() == 1) {
                        throw ex;
                    }
                    Map<String, Object> err = new LinkedHashMap<>();
                    err.put("index", i);
                    err.put("error", ex.getMessage());
                    errorRows.add(err);
                } catch (Exception ex) {
                    Map<String, Object> err = new LinkedHashMap<>();
                    err.put("index", i);
                    err.put("error", ex.getMessage());
                    errorRows.add(err);
                }
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("dryRun", dryRun);
            out.put("validCount", validRows.size());
            out.put("errorCount", errorRows.size());
            out.put("totalReconciledDays", LeaveCalculationEngine.round2(totalImportedDays));
            out.put("validRows", validRows);
            out.put("errorRows", errorRows);
            if (!dryRun && idemKey != null && !idemKey.trim().isEmpty()) {
                saveIdempotency(conn, ctx, idemKey.trim(), method, path, JsonUtil.toJson(body), 200, out);
            }
            return out;
        });
    }

    public Map<String, Object> adjustBalance(Hrm02SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may post manual balance adjustments or comp-off credits.");
        UUID empId = requireUuid(body, "employeeId", "HRM02_EMPLOYEE_REQUIRED");
        UUID ltId = requireUuid(body, "leaveTypeId", "HRM02_LEAVE_TYPE_REQUIRED");
        int year = intOr(body, "year", LocalDate.now().getYear());
        double delta = dblOr(body, "days", 0.0);
        String reasonCode = requireStr(body, "reasonCode", "HRM02_REASON_CODE_REQUIRED");
        String note = JsonUtil.str(body, "note");
        String evidenceRef = JsonUtil.str(body, "evidenceRef");
        String entryType = boolOr(body, "isCompOff", false) ? "COMP_OFF_CREDIT" : "ADJUSTMENT";
        if (delta == 0.0) throw new ProblemJson.ApiException(422, "HRM02_ZERO_ADJUSTMENT", "Unprocessable Entity", "Adjustment days must be non-zero.");

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> bal = ensureAndLockBalance(conn, ctx.getTenantId(), empId, ltId, year);
            double beforeAvail = (Double) bal.get("available");
            double afterAvail = LeaveCalculationEngine.round2(beforeAvail + delta);
            if (afterAvail < 0) {
                throw new ProblemJson.ApiException(409, "HRM02_NEGATIVE_BALANCE_CONFLICT", "Conflict",
                        "Adjustment would result in negative available balance.");
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.employee_leave_balances SET adjustment_days = adjustment_days + ?, updated_at = now(), row_version = row_version + 1 " +
                    "WHERE id = ? AND tenant_id = ?")) {
                ps.setDouble(1, delta);
                ps.setObject(2, UUID.fromString((String) bal.get("id")));
                ps.setObject(3, ctx.getTenantId());
                ps.executeUpdate();
            }
            UUID ledgerId = insertLedgerEntry(conn, ctx, empId, ltId, null, entryType, delta, beforeAvail, afterAvail, reasonCode, note, evidenceRef);
            emitOutbox(conn, ctx, "LEAVE_BALANCE", empId, "LeaveBalanceUpdated",
                    "{\"employeeId\":\"" + empId + "\",\"leaveTypeId\":\"" + ltId + "\",\"delta\":" + delta + ",\"entryType\":\"" + entryType + "\"}");
            recordAudit(conn, ctx, ctx.getCollegeId(), "HRM02_BALANCE_ADJUSTED", "LEAVE_BALANCE", ledgerId,
                    "{\"entryType\":\"" + entryType + "\",\"delta\":" + delta + "}");
            return loadSingleBalance(conn, ctx.getTenantId(), empId, ltId, year);
        });
    }

    public Map<String, Object> rolloverPeriod(Hrm02SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may execute period-end rollover.");
        UUID empId = requireUuid(body, "employeeId", "HRM02_EMPLOYEE_REQUIRED");
        UUID ltId = requireUuid(body, "leaveTypeId", "HRM02_LEAVE_TYPE_REQUIRED");
        int fromYear = intOr(body, "fromYear", LocalDate.now().getYear() - 1);
        double carryCap = dblOr(body, "carryForwardCap", 0.0);

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> oldBal = ensureAndLockBalance(conn, ctx.getTenantId(), empId, ltId, fromYear);
            double unused = (Double) oldBal.get("available");
            Map<String, Double> roll = LeaveCalculationEngine.computeRollover(unused, carryCap);
            double carried = roll.get("carriedForward");
            double expired = roll.get("expired");

            if (expired > 0) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.employee_leave_balances SET lapsed_days = lapsed_days + ?, updated_at = now(), row_version = row_version + 1 " +
                        "WHERE id = ? AND tenant_id = ?")) {
                    ps.setDouble(1, expired);
                    ps.setObject(2, UUID.fromString((String) oldBal.get("id")));
                    ps.setObject(3, ctx.getTenantId());
                    ps.executeUpdate();
                }
                insertLedgerEntry(conn, ctx, empId, ltId, null, "EXPIRY", -expired, unused, LeaveCalculationEngine.round2(unused - expired),
                        "PERIOD_EXPIRY", "Period-end expiry for " + fromYear, null);
            }
            if (carried > 0) {
                Map<String, Object> nextBal = ensureAndLockBalance(conn, ctx.getTenantId(), empId, ltId, fromYear + 1);
                double nextBefore = (Double) nextBal.get("available");
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.employee_leave_balances SET opening_days = opening_days + ?, updated_at = now(), row_version = row_version + 1 " +
                        "WHERE id = ? AND tenant_id = ?")) {
                    ps.setDouble(1, carried);
                    ps.setObject(2, UUID.fromString((String) nextBal.get("id")));
                    ps.setObject(3, ctx.getTenantId());
                    ps.executeUpdate();
                }
                insertLedgerEntry(conn, ctx, empId, ltId, null, "CARRY_FORWARD", carried, nextBefore,
                        LeaveCalculationEngine.round2(nextBefore + carried), "PERIOD_CARRY_FORWARD", "Carried forward from " + fromYear, null);
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("fromYear", fromYear);
            out.put("toYear", fromYear + 1);
            out.put("carriedForward", carried);
            out.put("expired", expired);
            return out;
        });
    }

    public Map<String, Object> getBalances(Hrm02SecurityContext ctx, UUID employeeId, Integer year) throws SQLException {
        int targetYear = year != null ? year : LocalDate.now().getYear();
        return db.withTenantTransaction(ctx, conn -> {
            UUID resolvedSelf = resolveCurrentEmployeeId(conn, ctx);
            UUID targetEmp = employeeId;
            if (ctx.isFaculty()) {
                if (resolvedSelf == null) {
                    return wrapItems(new ArrayList<Map<String, Object>>());
                }
                if (targetEmp != null && !targetEmp.equals(resolvedSelf)) {
                    throw new ProblemJson.ApiException(403, "HRM02_SELF_ONLY", "Forbidden", "Cannot query another employee's balances.");
                }
                targetEmp = resolvedSelf;
            }

            StringBuilder sql = new StringBuilder(
                    "SELECT b.id, b.employee_id, b.leave_type_id, lt.code AS leave_type_code, lt.name AS leave_type_name, lt.is_paid, " +
                    "b.leave_period_year, b.opening_days, b.allocated_days, b.adjustment_days, b.restored_days, " +
                    "b.consumed_days, b.reserved_days, b.lapsed_days, b.row_version " +
                    "FROM hrm.employee_leave_balances b " +
                    "JOIN hrm.leave_types lt ON lt.id = b.leave_type_id " +
                    "WHERE b.tenant_id = ? AND b.leave_period_year = ? ");
            List<Object> params = new ArrayList<>();
            params.add(ctx.getTenantId());
            params.add(targetYear);
            if (targetEmp != null) { sql.append("AND b.employee_id = ? "); params.add(targetEmp); }
            if (ctx.isHod() && ctx.getDepartmentId() != null) {
                sql.append("AND b.employee_id IN (SELECT id FROM hrm.employees WHERE tenant_id = ? AND department_id = ? AND deleted_at IS NULL) ");
                params.add(ctx.getTenantId());
                params.add(ctx.getDepartmentId());
            } else if ((ctx.isPrincipal() || ctx.isCollegeAdmin()) && ctx.getCollegeId() != null) {
                sql.append("AND b.employee_id IN (SELECT id FROM hrm.employees WHERE tenant_id = ? AND college_id = ? AND deleted_at IS NULL) ");
                params.add(ctx.getTenantId());
                params.add(ctx.getCollegeId());
            }
            sql.append("ORDER BY lt.code ASC LIMIT 100");

            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) items.add(mapBalance(rs));
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> getLedger(Hrm02SecurityContext ctx, UUID employeeId, int limit, int offset) throws SQLException {
        int bounded = Math.min(Math.max(limit, 1), MAX_PAGE_SIZE);
        int off = Math.max(offset, 0);
        return db.withTenantTransaction(ctx, conn -> {
            UUID resolvedSelf = resolveCurrentEmployeeId(conn, ctx);
            UUID targetEmp = employeeId;
            if (ctx.isFaculty()) {
                if (resolvedSelf == null) return wrapItems(new ArrayList<Map<String, Object>>());
                if (targetEmp != null && !targetEmp.equals(resolvedSelf)) {
                    throw new ProblemJson.ApiException(403, "HRM02_SELF_ONLY", "Forbidden", "Cannot query another employee's leave ledger.");
                }
                targetEmp = resolvedSelf;
            }
            StringBuilder sql = new StringBuilder(
                    "SELECT l.id, l.employee_id, l.leave_type_id, lt.code AS leave_type_code, l.application_id, l.entry_type, " +
                    "l.days, l.effective_date, l.balance_before, l.balance_after, l.reason_code, l.note, l.correlation_id, l.created_at " +
                    "FROM hrm.leave_ledger l JOIN hrm.leave_types lt ON lt.id = l.leave_type_id WHERE l.tenant_id = ? ");
            List<Object> params = new ArrayList<>();
            params.add(ctx.getTenantId());
            if (targetEmp != null) { sql.append("AND l.employee_id = ? "); params.add(targetEmp); }
            sql.append("ORDER BY l.created_at DESC LIMIT ? OFFSET ?");
            params.add(bounded);
            params.add(off);

            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getString("id"));
                        m.put("employeeId", rs.getString("employee_id"));
                        m.put("leaveTypeId", rs.getString("leave_type_id"));
                        m.put("leaveTypeCode", rs.getString("leave_type_code"));
                        m.put("applicationId", rs.getString("application_id"));
                        m.put("entryType", rs.getString("entry_type"));
                        m.put("days", rs.getDouble("days"));
                        m.put("effectiveDate", rs.getString("effective_date"));
                        m.put("balanceBefore", rs.getObject("balance_before") != null ? rs.getDouble("balance_before") : null);
                        m.put("balanceAfter", rs.getObject("balance_after") != null ? rs.getDouble("balance_after") : null);
                        m.put("reasonCode", rs.getString("reason_code"));
                        m.put("note", rs.getString("note"));
                        m.put("correlationId", rs.getString("correlation_id"));
                        m.put("createdAt", rs.getString("created_at"));
                        items.add(m);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    // =========================================================================
    // S2: Applications, Preview, Submit, Approvals, Delegations & Tail
    // =========================================================================

    public Map<String, Object> previewApplication(Hrm02SecurityContext ctx, Map<String, Object> body) throws SQLException {
        UUID leaveTypeId = requireUuid(body, "leaveTypeId", "HRM02_LEAVE_TYPE_REQUIRED");
        LocalDate fromDate = LocalDate.parse(requireStr(body, "fromDate", "HRM02_FROM_DATE_REQUIRED"));
        LocalDate toDate = LocalDate.parse(requireStr(body, "toDate", "HRM02_TO_DATE_REQUIRED"));
        String halfDaySlot = JsonUtil.str(body, "halfDaySlot");

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> lt = getLeaveTypeById(conn, ctx.getTenantId(), leaveTypeId);
            if (lt == null || !(Boolean) lt.get("isActive")) {
                throw new ProblemJson.ApiException(422, "HRM02_INACTIVE_LEAVE_TYPE", "Unprocessable Entity", "Leave type is inactive or not found.");
            }
            Map<String, Object> policy = findActivePolicyForType(conn, ctx.getTenantId(), leaveTypeId);
            Set<LocalDate> holidays = loadHolidaysForCollege(conn, ctx.getTenantId(), ctx.getCollegeId(), fromDate, toDate);
            Set<DayOfWeek> weeklyOffs = new HashSet<>(Arrays.asList(DayOfWeek.SUNDAY));

            boolean sandwich = policy != null && Boolean.TRUE.equals(policy.get("sandwichRule"));
            Integer minNotice = policy != null ? (Integer) policy.get("minNoticeDays") : null;
            Double maxConsec = policy != null && policy.get("maxConsecutiveDays") != null ? ((Number) policy.get("maxConsecutiveDays")).doubleValue() : null;

            LeaveCalculationEngine.CalculationResult calc = LeaveCalculationEngine.calculateDays(
                    fromDate, toDate, halfDaySlot, Boolean.TRUE.equals(lt.get("halfDayEnabled")),
                    sandwich, holidays, weeklyOffs, minNotice, maxConsec, null, LocalDate.now()
            );

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("totalDays", calc.totalDays);
            out.put("policyId", policy != null ? policy.get("id") : null);
            out.put("policyVersionId", policy != null ? policy.get("currentVersionId") : null);
            List<Map<String, Object>> daysOut = new ArrayList<>();
            for (LeaveCalculationEngine.DayBreakdown d : calc.days) {
                Map<String, Object> dm = new LinkedHashMap<>();
                dm.put("date", d.date.toString());
                dm.put("fraction", d.fraction);
                dm.put("isHoliday", d.isHoliday);
                dm.put("isWeeklyOff", d.isWeeklyOff);
                dm.put("isSandwichCounted", d.isSandwichCounted);
                daysOut.add(dm);
            }
            out.put("days", daysOut);
            return out;
        });
    }

    public Map<String, Object> createDraft(Hrm02SecurityContext ctx, Map<String, Object> body) throws SQLException {
        if (ctx.isCollegeAdmin() || ctx.isAuditor()) {
            throw new ProblemJson.ApiException(403, "HRM02_READ_ONLY_ROLE", "Forbidden",
                    "View-only roles cannot create leave applications.");
        }
        UUID leaveTypeId = requireUuid(body, "leaveTypeId", "HRM02_LEAVE_TYPE_REQUIRED");
        LocalDate fromDate = LocalDate.parse(requireStr(body, "fromDate", "HRM02_FROM_DATE_REQUIRED"));
        LocalDate toDate = LocalDate.parse(requireStr(body, "toDate", "HRM02_TO_DATE_REQUIRED"));
        String halfDaySlot = firstNonBlank(JsonUtil.str(body, "halfDaySlot"), "FULL_DAY");
        String reason = JsonUtil.str(body, "reason");
        UUID docRefId = optUuid(JsonUtil.str(body, "documentRefId"));
        UUID requestedEmpId = optUuid(JsonUtil.str(body, "employeeId"));

        return db.withTenantTransaction(ctx, conn -> {
            UUID selfEmpId = resolveCurrentEmployeeId(conn, ctx);
            UUID targetEmpId = requestedEmpId != null ? requestedEmpId : selfEmpId;
            boolean onBehalf = targetEmpId != null && selfEmpId != null && !targetEmpId.equals(selfEmpId);
            if (onBehalf && !ctx.isHrOperator()) {
                throw new ProblemJson.ApiException(403, "HRM02_ON_BEHALF_FORBIDDEN", "Forbidden",
                        "Only HR Officer (R18) or HR Manager (R17) may create on-behalf leave drafts.");
            }
            if (targetEmpId == null) {
                throw new ProblemJson.ApiException(422, "HRM02_NO_EMPLOYEE_LINK", "Unprocessable Entity",
                        "Caller has no linked HRM-01 employee record.");
            }

            Map<String, Object> lt = getLeaveTypeById(conn, ctx.getTenantId(), leaveTypeId);
            if (lt == null || !(Boolean) lt.get("isActive")) {
                throw new ProblemJson.ApiException(422, "HRM02_INACTIVE_LEAVE_TYPE", "Unprocessable Entity", "Leave type is inactive or not found.");
            }
            Map<String, Object> policy = findActivePolicyForType(conn, ctx.getTenantId(), leaveTypeId);
            Set<LocalDate> holidays = loadHolidaysForCollege(conn, ctx.getTenantId(), ctx.getCollegeId(), fromDate, toDate);
            LeaveCalculationEngine.CalculationResult calc = LeaveCalculationEngine.calculateDays(
                    fromDate, toDate, halfDaySlot, Boolean.TRUE.equals(lt.get("halfDayEnabled")),
                    policy != null && Boolean.TRUE.equals(policy.get("sandwichRule")),
                    holidays, new HashSet<>(Arrays.asList(DayOfWeek.SUNDAY)),
                    null, null, null, LocalDate.now()
            );

            UUID appId = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.leave_applications (id, tenant_id, employee_id, leave_type_id, policy_version_id, " +
                    "from_date, to_date, total_days, half_day_slot, reason, document_ref_id, on_behalf_by_actor_id, status, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?)")) {
                ps.setObject(1, appId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, targetEmpId);
                ps.setObject(4, leaveTypeId);
                if (policy != null && policy.get("currentVersionId") != null) {
                    ps.setObject(5, UUID.fromString((String) policy.get("currentVersionId")));
                } else {
                    ps.setNull(5, Types.OTHER);
                }
                ps.setDate(6, Date.valueOf(fromDate));
                ps.setDate(7, Date.valueOf(toDate));
                ps.setDouble(8, calc.totalDays);
                ps.setString(9, halfDaySlot);
                ps.setString(10, reason);
                if (docRefId != null) ps.setObject(11, docRefId); else ps.setNull(11, Types.OTHER);
                if (onBehalf) ps.setObject(12, ctx.getUserId()); else ps.setNull(12, Types.OTHER);
                ps.setObject(13, ctx.getUserId());
                ps.executeUpdate();
            }

            replaceApplicationDays(conn, ctx, appId, calc.days);
            appendHistory(conn, ctx, appId, null, "DRAFT", "CREATE_DRAFT", null, "Draft created");
            emitOutbox(conn, ctx, "LEAVE_APPLICATION", appId, "LeaveApplicationCreated",
                    "{\"applicationId\":\"" + appId + "\",\"employeeId\":\"" + targetEmpId + "\",\"status\":\"DRAFT\"}");
            return loadApplicationById(conn, ctx, appId);
        });
    }

    public Map<String, Object> submitApplication(Hrm02SecurityContext ctx, UUID appId, String idemKey, String method, String path) throws SQLException {
        if (ctx.isCollegeAdmin() || ctx.isAuditor()) {
            throw new ProblemJson.ApiException(403, "HRM02_READ_ONLY_ROLE", "Forbidden", "View-only roles cannot submit leave.");
        }
        return db.withTenantTransaction(ctx, conn -> {
            if (idemKey != null && !idemKey.trim().isEmpty()) {
                Map<String, Object> cached = findIdempotency(conn, ctx.getTenantId(), idemKey.trim(), method, path);
                if (cached != null) return cached;
            }
            Map<String, Object> app = requireApplicationRow(conn, ctx.getTenantId(), appId);
            String curStatus = (String) app.get("status");
            if (!"DRAFT".equals(curStatus) && !"RETURNED".equals(curStatus)) {
                LeaveCalculationEngine.assertValidTransition(curStatus, "PENDING_APPROVAL");
            }
            UUID empId = UUID.fromString((String) app.get("employeeId"));
            UUID selfEmpId = resolveCurrentEmployeeId(conn, ctx);
            boolean isSelf = selfEmpId != null && selfEmpId.equals(empId);
            if (!isSelf && !ctx.isHrOperator()) {
                throw new ProblemJson.ApiException(403, "HRM02_FORBIDDEN", "Forbidden",
                        "Cannot submit another employee's leave application.");
            }

            // Verify employee existence & status via HRM-01 (:8115) — fails closed with 503 if down (US-037)
            Map<String, Object> empCtx = hrm01Client.fetchEmployeePolicyContext(ctx, empId);
            String empStatus = String.valueOf(empCtx.get("status"));
            if ("EXITED".equals(empStatus) || "RETIRED".equals(empStatus) || "DECEASED".equals(empStatus) || "SUSPENDED".equals(empStatus)) {
                throw new ProblemJson.ApiException(422, "HRM02_EMPLOYEE_INELIGIBLE", "Unprocessable Entity",
                        "Employee status " + empStatus + " is not eligible for leave submission.");
            }

            UUID ltId = UUID.fromString((String) app.get("leaveTypeId"));
            LocalDate fromDate = LocalDate.parse((String) app.get("fromDate"));
            LocalDate toDate = LocalDate.parse((String) app.get("toDate"));
            double totalDays = ((Number) app.get("totalDays")).doubleValue();

            // Overlap guard (US-043) -> HTTP 409 Conflict
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id FROM hrm.leave_applications " +
                    "WHERE tenant_id = ? AND employee_id = ? AND id <> ? AND deleted_at IS NULL " +
                    "AND status IN ('PENDING_APPROVAL','APPROVED','SCHEDULED','AVAILED') " +
                    "AND from_date <= ? AND to_date >= ? LIMIT 1")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, empId);
                ps.setObject(3, appId);
                ps.setDate(4, Date.valueOf(toDate));
                ps.setDate(5, Date.valueOf(fromDate));
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        throw new ProblemJson.ApiException(409, "HRM02_OVERLAPPING_LEAVE", "Conflict",
                                "Leave dates overlap with an existing active or approved leave application.");
                    }
                }
            }

            // Policy version binding (CA-05) & pessimistic balance lock (US-035, US-042)
            Map<String, Object> policy = findActivePolicyForType(conn, ctx.getTenantId(), ltId);
            boolean allowNeg = policy != null && Boolean.TRUE.equals(policy.get("allowNegativeBalance"));
            boolean allowLwp = policy != null && Boolean.TRUE.equals(policy.get("allowLwpFallback"));
            UUID policyVersionId = policy != null && policy.get("currentVersionId") != null
                    ? UUID.fromString((String) policy.get("currentVersionId"))
                    : optUuid((String) app.get("policyVersionId"));

            Map<String, Object> bal = ensureAndLockBalance(conn, ctx.getTenantId(), empId, ltId, fromDate.getYear());
            double beforeAvail = (Double) bal.get("available");
            if (beforeAvail < totalDays && !allowNeg && !allowLwp) {
                throw new ProblemJson.ApiException(409, "HRM02_INSUFFICIENT_BALANCE", "Conflict",
                        "Insufficient available leave balance (" + beforeAvail + " < " + totalDays + ").");
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.employee_leave_balances SET reserved_days = reserved_days + ?, updated_at = now(), row_version = row_version + 1 " +
                    "WHERE id = ? AND tenant_id = ?")) {
                ps.setDouble(1, totalDays);
                ps.setObject(2, UUID.fromString((String) bal.get("id")));
                ps.setObject(3, ctx.getTenantId());
                ps.executeUpdate();
            }

            UUID assignedApprover = resolveInitialApprover(conn, ctx, empId, empCtx);
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.leave_applications SET status = 'PENDING_APPROVAL', policy_version_id = ?, " +
                    "assigned_approver_id = ?, submitted_at = now(), updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE id = ? AND tenant_id = ?")) {
                if (policyVersionId != null) ps.setObject(1, policyVersionId); else ps.setNull(1, Types.OTHER);
                if (assignedApprover != null) ps.setObject(2, assignedApprover); else ps.setNull(2, Types.OTHER);
                ps.setObject(3, ctx.getUserId());
                ps.setObject(4, appId);
                ps.setObject(5, ctx.getTenantId());
                ps.executeUpdate();
            }

            insertLedgerEntry(conn, ctx, empId, ltId, appId, "RESERVE", -totalDays, beforeAvail,
                    LeaveCalculationEngine.round2(beforeAvail - totalDays), "SUBMIT_RESERVE", "Reserved on submission", null);
            appendHistory(conn, ctx, appId, curStatus, "PENDING_APPROVAL", "SUBMIT", null, "Submitted for approval");
            emitOutbox(conn, ctx, "LEAVE_APPLICATION", appId, "LeaveApplicationSubmitted",
                    "{\"applicationId\":\"" + appId + "\",\"employeeId\":\"" + empId + "\",\"days\":" + totalDays + "}");
            recordAudit(conn, ctx, ctx.getCollegeId(), "HRM02_APPLICATION_SUBMITTED", "LEAVE_APPLICATION", appId,
                    "{\"days\":" + totalDays + "}");
            notificationAdapter.dispatchLeaveNotification(ctx.getTenantId(), empId, "LeaveApplicationSubmitted", appId, ctx.getCorrelationId());

            Map<String, Object> result = loadApplicationById(conn, ctx, appId);
            if (idemKey != null && !idemKey.trim().isEmpty()) {
                saveIdempotency(conn, ctx, idemKey.trim(), method, path, "{}", 200, result);
            }
            return result;
        });
    }

    public Map<String, Object> decideApplication(Hrm02SecurityContext ctx, UUID appId, String decision,
                                                 Map<String, Object> body, String idemKey, String method, String path) throws SQLException {
        if (!ctx.isHod() && !ctx.isPrincipal() && !ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM02_APPROVAL_FORBIDDEN", "Forbidden",
                    "Caller role " + ctx.getRoleCode() + " is not authorized to decide leave applications.");
        }
        if (ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM02_HR_NOT_LINE_APPROVER", "Forbidden",
                    "HR Manager (R17) is not a routine line approver (CA-03); HOD (R08) or Principal (R05) must decide.");
        }
        String remarks = JsonUtil.str(body, "remarks");
        if (("REJECTED".equals(decision) || "RETURNED".equals(decision)) && (remarks == null || remarks.isEmpty())) {
            throw new ProblemJson.ApiException(422, "HRM02_REMARKS_REQUIRED", "Unprocessable Entity",
                    "Remarks are mandatory when rejecting or returning a leave application.");
        }

        return db.withTenantTransaction(ctx, conn -> {
            if (idemKey != null && !idemKey.trim().isEmpty()) {
                Map<String, Object> cached = findIdempotency(conn, ctx.getTenantId(), idemKey.trim(), method, path);
                if (cached != null) return cached;
            }
            Map<String, Object> app = requireApplicationRow(conn, ctx.getTenantId(), appId);
            String curStatus = (String) app.get("status");
            LeaveCalculationEngine.assertValidTransition(curStatus, decision);

            UUID empId = UUID.fromString((String) app.get("employeeId"));
            UUID selfEmpId = resolveCurrentEmployeeId(conn, ctx);
            if (selfEmpId != null && selfEmpId.equals(empId)) {
                throw new ProblemJson.ApiException(403, "HRM02_SOD_SELF_APPROVAL_DENIED", "Forbidden",
                        "Segregation of duties violation: requester cannot approve or decide their own leave.");
            }

            // Scope check: HOD (own department only, and cannot approve another HOD's leave — HOD goes to Principal R05)
            UUID empDept = optUuid((String) app.get("employeeDepartmentId"));
            UUID empCollege = optUuid((String) app.get("employeeCollegeId"));
            UUID delegatedFrom = checkActiveDelegation(conn, ctx, empDept, empCollege);
            if (ctx.isHod() && delegatedFrom == null) {
                if (ctx.getDepartmentId() == null || !ctx.getDepartmentId().equals(empDept)) {
                    throw new ProblemJson.ApiException(403, "HRM02_HOD_DEPT_SCOPE", "Forbidden",
                            "HOD may only decide leave applications for their own department.");
                }
            }
            if (ctx.isPrincipal() && ctx.getCollegeId() != null && !ctx.getCollegeId().equals(empCollege)) {
                throw new ProblemJson.ApiException(403, "HRM02_COLLEGE_SCOPE", "Forbidden",
                        "Principal may only decide leave applications within their assigned college.");
            }

            UUID ltId = UUID.fromString((String) app.get("leaveTypeId"));
            LocalDate fromDate = LocalDate.parse((String) app.get("fromDate"));
            double totalDays = ((Number) app.get("totalDays")).doubleValue();
            Map<String, Object> bal = ensureAndLockBalance(conn, ctx.getTenantId(), empId, ltId, fromDate.getYear());
            double beforeAvail = (Double) bal.get("available");

            if ("APPROVED".equals(decision)) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.employee_leave_balances SET reserved_days = GREATEST(0, reserved_days - ?), " +
                        "consumed_days = consumed_days + ?, updated_at = now(), row_version = row_version + 1 WHERE id = ? AND tenant_id = ?")) {
                    ps.setDouble(1, totalDays);
                    ps.setDouble(2, totalDays);
                    ps.setObject(3, UUID.fromString((String) bal.get("id")));
                    ps.setObject(4, ctx.getTenantId());
                    ps.executeUpdate();
                }
                insertLedgerEntry(conn, ctx, empId, ltId, appId, "CONSUMED", 0.0, beforeAvail, beforeAvail,
                        "APPROVE_CONSUME", "Converted reserved days to consumed", null);
            } else {
                // REJECTED or RETURNED releases reserved days back to available
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.employee_leave_balances SET reserved_days = GREATEST(0, reserved_days - ?), " +
                        "updated_at = now(), row_version = row_version + 1 WHERE id = ? AND tenant_id = ?")) {
                    ps.setDouble(1, totalDays);
                    ps.setObject(2, UUID.fromString((String) bal.get("id")));
                    ps.setObject(3, ctx.getTenantId());
                    ps.executeUpdate();
                }
                insertLedgerEntry(conn, ctx, empId, ltId, appId, "RELEASE", totalDays, beforeAvail,
                        LeaveCalculationEngine.round2(beforeAvail + totalDays), decision + "_RELEASE", "Released reserved days", null);
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.leave_applications SET status = ?, decided_at = now(), updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE id = ? AND tenant_id = ?")) {
                ps.setString(1, decision);
                ps.setObject(2, ctx.getUserId());
                ps.setObject(3, appId);
                ps.setObject(4, ctx.getTenantId());
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.leave_approvals (tenant_id, application_id, decision, approved_by_actor_id, delegated_from_actor_id, remarks) " +
                    "VALUES (?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, appId);
                ps.setString(3, decision);
                ps.setObject(4, ctx.getUserId());
                if (delegatedFrom != null) ps.setObject(5, delegatedFrom); else ps.setNull(5, Types.OTHER);
                ps.setString(6, remarks);
                ps.executeUpdate();
            }

            String eventType = "APPROVED".equals(decision) ? "LeaveApplicationApproved"
                    : ("REJECTED".equals(decision) ? "LeaveApplicationRejected" : "LeaveApplicationReturned");
            appendHistory(conn, ctx, appId, curStatus, decision, decision, delegatedFrom, remarks);
            emitOutbox(conn, ctx, "LEAVE_APPLICATION", appId, eventType,
                    "{\"applicationId\":\"" + appId + "\",\"approvedByActorId\":\"" + ctx.getUserId() + "\"" +
                    (delegatedFrom != null ? ",\"delegatedFromActorId\":\"" + delegatedFrom + "\"" : "") + "}");
            recordAudit(conn, ctx, empCollege, "HRM02_APPLICATION_" + decision, "LEAVE_APPLICATION", appId,
                    "{\"approvedBy\":\"" + ctx.getUserId() + "\"" +
                    (delegatedFrom != null ? ",\"delegatedFrom\":\"" + delegatedFrom + "\"" : "") + "}");
            notificationAdapter.dispatchLeaveNotification(ctx.getTenantId(), empId, eventType, appId, ctx.getCorrelationId());

            Map<String, Object> result = loadApplicationById(conn, ctx, appId);
            if (idemKey != null && !idemKey.trim().isEmpty()) {
                saveIdempotency(conn, ctx, idemKey.trim(), method, path, "{}", 200, result);
            }
            return result;
        });
    }

    public Map<String, Object> recordPrincipalExternalApproval(Hrm02SecurityContext ctx, UUID appId, Map<String, Object> body) throws SQLException {
        requireHrManager(ctx, "Only HR Manager (R17) may record external trustee/management approval for Principal leave.");
        String extRef = requireStr(body, "externalApprovalRef", "HRM02_EXTERNAL_REF_REQUIRED");
        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> app = requireApplicationRow(conn, ctx.getTenantId(), appId);
            String curStatus = (String) app.get("status");
            LeaveCalculationEngine.assertValidTransition(curStatus, "APPROVED");
            UUID empId = UUID.fromString((String) app.get("employeeId"));
            UUID selfEmpId = resolveCurrentEmployeeId(conn, ctx);
            if (selfEmpId != null && selfEmpId.equals(empId)) {
                throw new ProblemJson.ApiException(403, "HRM02_SOD_SELF_APPROVAL_DENIED", "Forbidden", "Cannot record external approval on own leave.");
            }
            UUID ltId = UUID.fromString((String) app.get("leaveTypeId"));
            LocalDate fromDate = LocalDate.parse((String) app.get("fromDate"));
            double totalDays = ((Number) app.get("totalDays")).doubleValue();
            Map<String, Object> bal = ensureAndLockBalance(conn, ctx.getTenantId(), empId, ltId, fromDate.getYear());
            double beforeAvail = (Double) bal.get("available");

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.employee_leave_balances SET reserved_days = GREATEST(0, reserved_days - ?), " +
                    "consumed_days = consumed_days + ?, updated_at = now(), row_version = row_version + 1 WHERE id = ? AND tenant_id = ?")) {
                ps.setDouble(1, totalDays);
                ps.setDouble(2, totalDays);
                ps.setObject(3, UUID.fromString((String) bal.get("id")));
                ps.setObject(4, ctx.getTenantId());
                ps.executeUpdate();
            }
            insertLedgerEntry(conn, ctx, empId, ltId, appId, "CONSUMED", 0.0, beforeAvail, beforeAvail,
                    "EXTERNAL_APPROVE_CONSUME", "Recorded external management approval: " + extRef, extRef);

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.leave_approvals (tenant_id, application_id, decision, approved_by_actor_id, remarks) " +
                    "VALUES (?, ?, 'APPROVED', ?, ?)")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, appId);
                ps.setObject(3, ctx.getUserId());
                ps.setString(4, "EXTERNAL_TRUSTEE_APPROVAL: " + extRef);
                ps.executeUpdate();
            }
            appendHistory(conn, ctx, appId, curStatus, "APPROVED", "RECORD_EXTERNAL_APPROVAL", null, extRef);
            emitOutbox(conn, ctx, "LEAVE_APPLICATION", appId, "LeaveApplicationApproved",
                    "{\"applicationId\":\"" + appId + "\",\"externalApprovalRef\":\"" + extRef + "\"}");
            Map<String, Object> out = loadApplicationById(conn, ctx, appId);
            out.put("externalApprovalRecorded", true);
            out.put("externalApprovalRef", extRef);
            return out;
        });
    }

    public Map<String, Object> withdrawApplication(Hrm02SecurityContext ctx, UUID appId) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> app = requireApplicationRow(conn, ctx.getTenantId(), appId);
            String curStatus = (String) app.get("status");
            LeaveCalculationEngine.assertValidTransition(curStatus, "WITHDRAWN");
            UUID empId = UUID.fromString((String) app.get("employeeId"));
            UUID selfEmpId = resolveCurrentEmployeeId(conn, ctx);
            if ((selfEmpId == null || !selfEmpId.equals(empId)) && !ctx.isHrOperator()) {
                throw new ProblemJson.ApiException(403, "HRM02_FORBIDDEN", "Forbidden", "Only the applicant may withdraw their leave.");
            }
            if ("SUBMITTED".equals(curStatus) || "PENDING_APPROVAL".equals(curStatus)) {
                UUID ltId = UUID.fromString((String) app.get("leaveTypeId"));
                LocalDate fromDate = LocalDate.parse((String) app.get("fromDate"));
                double totalDays = ((Number) app.get("totalDays")).doubleValue();
                Map<String, Object> bal = ensureAndLockBalance(conn, ctx.getTenantId(), empId, ltId, fromDate.getYear());
                double beforeAvail = (Double) bal.get("available");
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.employee_leave_balances SET reserved_days = GREATEST(0, reserved_days - ?), updated_at = now(), row_version = row_version + 1 " +
                        "WHERE id = ? AND tenant_id = ?")) {
                    ps.setDouble(1, totalDays);
                    ps.setObject(2, UUID.fromString((String) bal.get("id")));
                    ps.setObject(3, ctx.getTenantId());
                    ps.executeUpdate();
                }
                insertLedgerEntry(conn, ctx, empId, ltId, appId, "RELEASE", totalDays, beforeAvail,
                        LeaveCalculationEngine.round2(beforeAvail + totalDays), "WITHDRAW_RELEASE", "Withdrawn by applicant", null);
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.leave_applications SET status = 'WITHDRAWN', updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE id = ? AND tenant_id = ?")) {
                ps.setObject(1, ctx.getUserId());
                ps.setObject(2, appId);
                ps.setObject(3, ctx.getTenantId());
                ps.executeUpdate();
            }
            appendHistory(conn, ctx, appId, curStatus, "WITHDRAWN", "WITHDRAW", null, "Withdrawn by applicant");
            emitOutbox(conn, ctx, "LEAVE_APPLICATION", appId, "LeaveApplicationWithdrawn", "{\"applicationId\":\"" + appId + "\"}");
            return loadApplicationById(conn, ctx, appId);
        });
    }

    public Map<String, Object> modifyApplication(Hrm02SecurityContext ctx, UUID appId, Map<String, Object> body,
                                                 String idemKey, String method, String path) throws SQLException {
        String modType = firstNonBlank(JsonUtil.str(body, "modificationType"), "FULL_CANCEL");
        String reason = requireStr(body, "reason", "HRM02_REASON_REQUIRED");
        double restoreDays = dblOr(body, "restoreDays", -1.0);

        return db.withTenantTransaction(ctx, conn -> {
            if (idemKey != null && !idemKey.trim().isEmpty()) {
                Map<String, Object> cached = findIdempotency(conn, ctx.getTenantId(), idemKey.trim(), method, path);
                if (cached != null) return cached;
            }
            Map<String, Object> app = requireApplicationRow(conn, ctx.getTenantId(), appId);
            String curStatus = (String) app.get("status");
            if (!"APPROVED".equals(curStatus) && !"SCHEDULED".equals(curStatus) && !"AVAILED".equals(curStatus)) {
                LeaveCalculationEngine.assertValidTransition(curStatus, "CANCELLED");
            }
            UUID empId = UUID.fromString((String) app.get("employeeId"));
            UUID selfEmpId = resolveCurrentEmployeeId(conn, ctx);
            boolean isSelf = selfEmpId != null && selfEmpId.equals(empId);
            if ("RECALL".equals(modType) && !ctx.isHod() && !ctx.isPrincipal()) {
                throw new ProblemJson.ApiException(403, "HRM02_RECALL_FORBIDDEN", "Forbidden",
                        "Only HOD (R08) or Principal (R05) may recall leave (HR Manager R17 cannot recall/approve).");
            }
            if ("PARTIAL_CANCEL".equals(modType) && !isSelf) {
                throw new ProblemJson.ApiException(403, "HRM02_PARTIAL_CANCEL_SELF_ONLY", "Forbidden",
                        "Only the employee may partially cancel leave before it starts.");
            }
            if (!isSelf && !ctx.isHod() && !ctx.isPrincipal()) {
                throw new ProblemJson.ApiException(403, "HRM02_FORBIDDEN", "Forbidden", "Not authorized to cancel/modify this leave.");
            }

            double origDays = ((Number) app.get("totalDays")).doubleValue();
            double toRestore = restoreDays >= 0 ? Math.min(restoreDays, origDays) : origDays;
            UUID ltId = UUID.fromString((String) app.get("leaveTypeId"));
            LocalDate origFrom = LocalDate.parse((String) app.get("fromDate"));
            LocalDate origTo = LocalDate.parse((String) app.get("toDate"));
            LocalDate today = LocalDate.now();

            if ("PARTIAL_CANCEL".equals(modType) && !origFrom.isAfter(today)) {
                throw new ProblemJson.ApiException(409, "HRM02_PARTIAL_CANCEL_ALREADY_STARTED", "Conflict",
                        "Partial cancellation is only permitted before leave has started; use CURTAILMENT for leave in progress.");
            }
            if ("RECALL".equals(modType) && !origFrom.isAfter(today)) {
                String recallDateStr = JsonUtil.str(body, "recallEffectiveDate");
                LocalDate recallDate = recallDateStr != null && !recallDateStr.isEmpty() ? LocalDate.parse(recallDateStr) : today;
                Set<LocalDate> hols = loadHolidaysForCollege(conn, ctx.getTenantId(), ctx.getCollegeId(), today, today.plusDays(14));
                LocalDate minNoticeDate = today.plusDays(1);
                while (minNoticeDate.getDayOfWeek() == DayOfWeek.SUNDAY || hols.contains(minNoticeDate)) {
                    minNoticeDate = minNoticeDate.plusDays(1);
                }
                if (recallDate.isBefore(minNoticeDate)) {
                    throw new ProblemJson.ApiException(422, "HRM02_RECALL_NOTICE_VIOLATION", "Unprocessable Entity",
                            "Recalling leave already in progress requires at least 1 working day notice (earliest: " + minNoticeDate + ").");
                }
            }

            Map<String, Object> bal = ensureAndLockBalance(conn, ctx.getTenantId(), empId, ltId, origFrom.getYear());
            double beforeAvail = (Double) bal.get("available");
            if (toRestore > 0) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.employee_leave_balances SET restored_days = restored_days + ?, updated_at = now(), row_version = row_version + 1 " +
                        "WHERE id = ? AND tenant_id = ?")) {
                    ps.setDouble(1, toRestore);
                    ps.setObject(2, UUID.fromString((String) bal.get("id")));
                    ps.setObject(3, ctx.getTenantId());
                    ps.executeUpdate();
                }
                insertLedgerEntry(conn, ctx, empId, ltId, appId, "CANCELLATION_REVERSAL", toRestore, beforeAvail,
                        LeaveCalculationEngine.round2(beforeAvail + toRestore), modType, reason, null);
            }

            String nextStatus = "FULL_CANCEL".equals(modType) ? "CANCELLED" : curStatus;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.leave_applications SET status = ?, " +
                    "updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE id = ? AND tenant_id = ?")) {
                ps.setString(1, nextStatus);
                ps.setObject(2, ctx.getUserId());
                ps.setObject(3, appId);
                ps.setObject(4, ctx.getTenantId());
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.leave_cancellations_modifications (tenant_id, application_id, modification_type, requested_by_actor_id, " +
                    "approved_by_actor_id, original_from_date, original_to_date, restored_days, reason) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, appId);
                ps.setString(3, modType);
                ps.setObject(4, ctx.getUserId());
                ps.setObject(5, ctx.getUserId());
                ps.setDate(6, Date.valueOf(origFrom));
                ps.setDate(7, Date.valueOf(origTo));
                ps.setDouble(8, toRestore);
                ps.setString(9, reason);
                ps.executeUpdate();
            }

            String eventName = "FULL_CANCEL".equals(modType) ? "LeaveApplicationCancelled" : "LeaveApplicationModified";
            appendHistory(conn, ctx, appId, curStatus, nextStatus, modType, null, reason);
            emitOutbox(conn, ctx, "LEAVE_APPLICATION", appId, eventName,
                    "{\"applicationId\":\"" + appId + "\",\"modificationType\":\"" + modType + "\",\"restoredDays\":" + toRestore + "}");
            notificationAdapter.dispatchLeaveNotification(ctx.getTenantId(), empId, eventName, appId, ctx.getCorrelationId());

            // Emit LeavePayImpactAdjusted for unpaid/LWP leave modifications (CA-12, US-054)
            Map<String, Object> lt = getLeaveTypeById(conn, ctx.getTenantId(), ltId);
            if (lt != null && Boolean.FALSE.equals(lt.get("isPaid"))) {
                emitOutbox(conn, ctx, "LEAVE_APPLICATION", appId, "LeavePayImpactAdjusted",
                        "{\"applicationId\":\"" + appId + "\",\"employeeId\":\"" + empId + "\",\"lwpDeltaDays\":" + (-toRestore) + "}");
            }

            Map<String, Object> result = loadApplicationById(conn, ctx, appId);
            if (idemKey != null && !idemKey.trim().isEmpty()) {
                saveIdempotency(conn, ctx, idemKey.trim(), method, path, "{}", 200, result);
            }
            return result;
        });
    }

    public Map<String, Object> searchApplications(Hrm02SecurityContext ctx, String status, int limit, int offset) throws SQLException {
        int bounded = Math.min(Math.max(limit, 1), MAX_PAGE_SIZE);
        int off = Math.max(offset, 0);
        return db.withTenantTransaction(ctx, conn -> {
            UUID selfEmpId = resolveCurrentEmployeeId(conn, ctx);
            StringBuilder sql = new StringBuilder(
                    "SELECT a.id, a.employee_id, a.leave_type_id, lt.code AS leave_type_code, lt.name AS leave_type_name, " +
                    "a.policy_version_id, a.from_date, a.to_date, " +
                    "GREATEST(0, a.total_days - COALESCE((SELECT SUM(m.restored_days) FROM hrm.leave_cancellations_modifications m WHERE m.application_id = a.id AND m.tenant_id = a.tenant_id), 0)) AS total_days, " +
                    "a.half_day_slot, a.reason, a.document_ref_id, " +
                    "a.status, a.on_behalf_by_actor_id, a.assigned_approver_id, a.attendance_conflict_flag, a.row_version, a.created_at, " +
                    "e.employee_no, e.college_id, e.department_id, p.display_name AS employee_name " +
                    "FROM hrm.leave_applications a " +
                    "JOIN hrm.leave_types lt ON lt.id = a.leave_type_id " +
                    "LEFT JOIN hrm.employees e ON e.id = a.employee_id " +
                    "LEFT JOIN core.persons p ON p.id = e.person_id " +
                    "WHERE a.tenant_id = ? AND a.deleted_at IS NULL ");
            List<Object> params = new ArrayList<>();
            params.add(ctx.getTenantId());

            if (ctx.isFaculty()) {
                if (selfEmpId == null) return wrapItems(new ArrayList<Map<String, Object>>());
                sql.append("AND a.employee_id = ? ");
                params.add(selfEmpId);
            } else if (ctx.isHod() && ctx.getDepartmentId() != null) {
                sql.append("AND e.department_id = ? ");
                params.add(ctx.getDepartmentId());
            } else if ((ctx.isPrincipal() || ctx.isCollegeAdmin()) && ctx.getCollegeId() != null) {
                sql.append("AND e.college_id = ? ");
                params.add(ctx.getCollegeId());
            }

            if (status != null && !status.trim().isEmpty()) {
                sql.append("AND a.status = ? ");
                params.add(status.trim().toUpperCase(Locale.ROOT));
            }
            sql.append("ORDER BY a.created_at DESC LIMIT ? OFFSET ?");
            params.add(bounded);
            params.add(off);

            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) items.add(projectApplication(rs, ctx));
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> getApplication(Hrm02SecurityContext ctx, UUID appId) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> loadApplicationById(conn, ctx, appId));
    }

    public Map<String, Object> createDelegation(Hrm02SecurityContext ctx, Map<String, Object> body) throws SQLException {
        if (!ctx.isHod() && !ctx.isPrincipal() && !ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM02_DELEGATION_FORBIDDEN", "Forbidden",
                    "Only HOD (R08), Principal (R05), or HR Manager (R17) may create approval delegations.");
        }
        UUID delegatorId = optUuid(JsonUtil.str(body, "delegatorId"));
        if (delegatorId == null) delegatorId = ctx.getUserId();
        UUID delegateId = requireUuid(body, "delegateId", "HRM02_DELEGATE_REQUIRED");
        if (delegatorId.equals(delegateId)) {
            throw new ProblemJson.ApiException(422, "HRM02_SELF_DELEGATION_FORBIDDEN", "Unprocessable Entity",
                    "Delegator and delegate cannot be the same user.");
        }
        String scopeType = firstNonBlank(JsonUtil.str(body, "scopeType"), ctx.isHod() ? "DEPARTMENT" : "COLLEGE");
        UUID scopeRefId = optUuid(JsonUtil.str(body, "scopeRefId"));
        if (scopeRefId == null) scopeRefId = "DEPARTMENT".equals(scopeType) ? ctx.getDepartmentId() : ctx.getCollegeId();
        if (scopeRefId == null) {
            throw new ProblemJson.ApiException(422, "HRM02_SCOPE_REF_REQUIRED", "Unprocessable Entity", "scopeRefId is required.");
        }
        LocalDate validFrom = LocalDate.parse(requireStr(body, "validFrom", "HRM02_VALID_FROM_REQUIRED"));
        LocalDate validTo = LocalDate.parse(requireStr(body, "validTo", "HRM02_VALID_TO_REQUIRED"));
        if (validTo.isBefore(validFrom)) {
            throw new ProblemJson.ApiException(422, "HRM02_INVALID_DATE_RANGE", "Unprocessable Entity", "validTo must be >= validFrom.");
        }

        UUID finalDelegator = delegatorId;
        UUID finalScopeRef = scopeRefId;
        return db.withTenantTransaction(ctx, conn -> {
            // Block sub-delegation (CA-04): if caller is acting purely as a delegate for this scope, deny re-delegation
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT 1 FROM hrm.leave_delegations WHERE tenant_id = ? AND delegate_id = ? AND scope_ref_id = ? " +
                    "AND revoked_at IS NULL AND valid_from <= CURRENT_DATE AND valid_to >= CURRENT_DATE LIMIT 1")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, ctx.getUserId());
                ps.setObject(3, finalScopeRef);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        throw new ProblemJson.ApiException(403, "HRM02_SUB_DELEGATION_FORBIDDEN", "Forbidden",
                                "Delegates cannot re-delegate delegated approval authority (CA-04).");
                    }
                }
            }

            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.leave_delegations (id, tenant_id, delegator_id, delegate_id, scope_type, scope_ref_id, valid_from, valid_to, reason, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, finalDelegator);
                ps.setObject(4, delegateId);
                ps.setString(5, scopeType);
                ps.setObject(6, finalScopeRef);
                ps.setDate(7, Date.valueOf(validFrom));
                ps.setDate(8, Date.valueOf(validTo));
                ps.setString(9, JsonUtil.str(body, "reason"));
                ps.setObject(10, ctx.getUserId());
                ps.executeUpdate();
            }
            recordAudit(conn, ctx, ctx.getCollegeId(), "HRM02_DELEGATION_CREATED", "LEAVE_DELEGATION", id,
                    "{\"delegatorId\":\"" + finalDelegator + "\",\"delegateId\":\"" + delegateId + "\"}");
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id.toString());
            m.put("delegatorId", finalDelegator.toString());
            m.put("delegateId", delegateId.toString());
            m.put("scopeType", scopeType);
            m.put("scopeRefId", finalScopeRef.toString());
            m.put("validFrom", validFrom.toString());
            m.put("validTo", validTo.toString());
            return m;
        });
    }

    public Map<String, Object> listDelegations(Hrm02SecurityContext ctx) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, delegator_id, delegate_id, scope_type, scope_ref_id, valid_from, valid_to, revoked_at, reason " +
                    "FROM hrm.leave_delegations WHERE tenant_id = ? ORDER BY created_at DESC LIMIT 100")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getString("id"));
                        m.put("delegatorId", rs.getString("delegator_id"));
                        m.put("delegateId", rs.getString("delegate_id"));
                        m.put("scopeType", rs.getString("scope_type"));
                        m.put("scopeRefId", rs.getString("scope_ref_id"));
                        m.put("validFrom", rs.getString("valid_from"));
                        m.put("validTo", rs.getString("valid_to"));
                        m.put("revokedAt", rs.getString("revoked_at"));
                        m.put("reason", rs.getString("reason"));
                        items.add(m);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> revokeDelegation(Hrm02SecurityContext ctx, UUID delegationId) throws SQLException {
        if (!ctx.isHod() && !ctx.isPrincipal() && !ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM02_DELEGATION_FORBIDDEN", "Forbidden", "Not authorized to revoke delegation.");
        }
        return db.withTenantTransaction(ctx, conn -> {
            int upd;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.leave_delegations SET revoked_at = now(), revoked_by = ?, updated_at = now(), row_version = row_version + 1 " +
                    "WHERE id = ? AND tenant_id = ? AND revoked_at IS NULL")) {
                ps.setObject(1, ctx.getUserId());
                ps.setObject(2, delegationId);
                ps.setObject(3, ctx.getTenantId());
                upd = ps.executeUpdate();
            }
            if (upd == 0) throw new ProblemJson.ApiException(404, "HRM02_NOT_FOUND", "Not Found", "Active delegation not found.");
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", delegationId.toString());
            out.put("revoked", true);
            return out;
        });
    }

    public Map<String, Object> progressLifecycleTail(Hrm02SecurityContext ctx, LocalDate asOfDate) throws SQLException {
        requireHrOperator(ctx, "Only HR roles may trigger lifecycle progression.");
        LocalDate ref = asOfDate != null ? asOfDate : LocalDate.now();
        return db.withTenantTransaction(ctx, conn -> {
            int scheduled = 0, availed = 0, completed = 0;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.leave_applications SET status = 'SCHEDULED', updated_at = now(), row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND status = 'APPROVED' AND from_date > ? AND deleted_at IS NULL")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setDate(2, Date.valueOf(ref));
                scheduled = ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.leave_applications SET status = 'AVAILED', updated_at = now(), row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND status IN ('APPROVED','SCHEDULED') AND from_date <= ? AND to_date >= ? AND deleted_at IS NULL")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setDate(2, Date.valueOf(ref));
                ps.setDate(3, Date.valueOf(ref));
                availed = ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.leave_applications SET status = 'COMPLETED', updated_at = now(), row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND status IN ('APPROVED','SCHEDULED','AVAILED') AND to_date < ? AND deleted_at IS NULL")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setDate(2, Date.valueOf(ref));
                completed = ps.executeUpdate();
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("asOfDate", ref.toString());
            out.put("scheduledCount", scheduled);
            out.put("availedCount", availed);
            out.put("completedCount", completed);
            return out;
        });
    }

    // =========================================================================
    // S4: Operational Views & Downstream / Inbound Integration Contracts
    // =========================================================================

    public Map<String, Object> getAwayCalendar(Hrm02SecurityContext ctx, LocalDate fromDate, LocalDate toDate) throws SQLException {
        LocalDate from = fromDate != null ? fromDate : LocalDate.now().withDayOfMonth(1);
        LocalDate to = toDate != null ? toDate : from.plusMonths(1);
        return db.withTenantTransaction(ctx, conn -> {
            StringBuilder sql = new StringBuilder(
                    "SELECT a.id, a.employee_id, e.employee_no, p.display_name, e.department_id, e.college_id, " +
                    "lt.code AS leave_type_code, a.from_date, a.to_date, " +
                    "GREATEST(0, a.total_days - COALESCE((SELECT SUM(m.restored_days) FROM hrm.leave_cancellations_modifications m WHERE m.application_id = a.id AND m.tenant_id = a.tenant_id), 0)) AS total_days, " +
                    "a.status " +
                    "FROM hrm.leave_applications a " +
                    "JOIN hrm.leave_types lt ON lt.id = a.leave_type_id " +
                    "LEFT JOIN hrm.employees e ON e.id = a.employee_id " +
                    "LEFT JOIN core.persons p ON p.id = e.person_id " +
                    "WHERE a.tenant_id = ? AND a.deleted_at IS NULL " +
                    "AND a.status IN ('PENDING_APPROVAL','APPROVED','SCHEDULED','AVAILED','COMPLETED') " +
                    "AND a.from_date <= ? AND a.to_date >= ? ");
            List<Object> params = new ArrayList<>();
            params.add(ctx.getTenantId());
            params.add(Date.valueOf(to));
            params.add(Date.valueOf(from));
            if (ctx.isHod() && ctx.getDepartmentId() != null) {
                sql.append("AND e.department_id = ? ");
                params.add(ctx.getDepartmentId());
            } else if ((ctx.isPrincipal() || ctx.isCollegeAdmin()) && ctx.getCollegeId() != null) {
                sql.append("AND e.college_id = ? ");
                params.add(ctx.getCollegeId());
            }
            sql.append("ORDER BY a.from_date ASC LIMIT 200");

            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("applicationId", rs.getString("id"));
                        m.put("employeeId", rs.getString("employee_id"));
                        m.put("employeeNo", rs.getString("employee_no"));
                        m.put("displayName", rs.getString("display_name"));
                        m.put("leaveTypeCode", rs.getString("leave_type_code"));
                        m.put("fromDate", rs.getString("from_date"));
                        m.put("toDate", rs.getString("to_date"));
                        m.put("totalDays", rs.getDouble("total_days"));
                        m.put("status", rs.getString("status"));
                        items.add(m);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> getAttendanceLeaveOutcomes(Hrm02SecurityContext ctx, LocalDate fromDate, LocalDate toDate) throws SQLException {
        return getAwayCalendar(ctx, fromDate, toDate);
    }

    public Map<String, Object> getPayrollLwpImpact(Hrm02SecurityContext ctx, int year) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT a.employee_id, e.employee_no, " +
                    "SUM(GREATEST(0, a.total_days - COALESCE((SELECT SUM(m.restored_days) FROM hrm.leave_cancellations_modifications m WHERE m.application_id = a.id AND m.tenant_id = a.tenant_id), 0))) AS lwp_days " +
                    "FROM hrm.leave_applications a " +
                    "JOIN hrm.leave_types lt ON lt.id = a.leave_type_id " +
                    "JOIN hrm.employees e ON e.id = a.employee_id " +
                    "WHERE a.tenant_id = ? AND a.deleted_at IS NULL AND lt.is_paid = false " +
                    "AND a.status IN ('APPROVED','SCHEDULED','AVAILED','COMPLETED') " +
                    "AND EXTRACT(YEAR FROM a.from_date) = ? " +
                    "GROUP BY a.employee_id, e.employee_no")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setInt(2, year);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("employeeRef", rs.getString("employee_id"));
                        m.put("employeeNo", rs.getString("employee_no"));
                        m.put("lwpDays", rs.getDouble("lwp_days"));
                        m.put("year", year);
                        items.add(m);
                    }
                }
            }
            return wrapItems(items);
        });
    }

    public Map<String, Object> getExitLeaveSummary(Hrm02SecurityContext ctx, UUID employeeId) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT b.leave_type_id, lt.code, lt.is_encashable, " +
                    "(b.opening_days + b.allocated_days + b.adjustment_days + b.restored_days - b.consumed_days - b.reserved_days - b.lapsed_days) AS available " +
                    "FROM hrm.employee_leave_balances b JOIN hrm.leave_types lt ON lt.id = b.leave_type_id " +
                    "WHERE b.tenant_id = ? AND b.employee_id = ? AND b.leave_period_year = ?")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, employeeId);
                ps.setInt(3, LocalDate.now().getYear());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        double avail = Math.max(0.0, rs.getDouble("available"));
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("leaveTypeCode", rs.getString("code"));
                        m.put("availableDays", avail);
                        m.put("encashmentEligibleDays", rs.getBoolean("is_encashable") ? avail : 0.0);
                        items.add(m);
                    }
                }
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("employeeRef", employeeId.toString());
            out.put("balances", items);
            return out;
        });
    }

    public Map<String, Object> processHrm01Event(Hrm02SecurityContext ctx, Map<String, Object> body) throws SQLException {
        requireHrOperator(ctx, "Only HR roles or service callers may dispatch HRM-01 lifecycle events.");
        String eventType = requireStr(body, "eventType", "HRM02_EVENT_TYPE_REQUIRED");
        UUID empId = requireUuid(body, "employeeId", "HRM02_EMPLOYEE_REQUIRED");

        return db.withTenantTransaction(ctx, conn -> {
            int affected = 0;
            if ("JOINER_ACTIVATED".equals(eventType)) {
                UUID ltId = optUuid(JsonUtil.str(body, "leaveTypeId"));
                UUID polId = optUuid(JsonUtil.str(body, "policyId"));
                double quota = dblOr(body, "annualQuota", 12.0);
                String joinStr = JsonUtil.str(body, "dateOfJoining");
                LocalDate joinDate = joinStr != null && !joinStr.isEmpty() ? LocalDate.parse(joinStr) : LocalDate.now();
                int year = intOr(body, "year", joinDate.getYear());
                double prorated = LeaveCalculationEngine.computeJoiningProration(quota, joinDate, year);
                if (ltId != null && prorated > 0) {
                    try {
                        allocateSingleTx(conn, ctx, empId, ltId, polId, year, prorated, "ALLOCATION", "Joiner prorated allocation");
                        affected = 1;
                    } catch (ProblemJson.ApiException dupEx) {
                        if (dupEx.getStatus() == 409) {
                            Map<String, Object> out = new LinkedHashMap<>();
                            out.put("eventType", eventType);
                            out.put("employeeId", empId.toString());
                            out.put("alreadyAllocated", true);
                            out.put("processed", true);
                            return out;
                        }
                        throw dupEx;
                    }
                }
            } else if ("ASSIGNMENT_CHANGED".equals(eventType)) {
                UUID newApprover = optUuid(JsonUtil.str(body, "newApproverId"));
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.leave_applications SET assigned_approver_id = ?, updated_at = now(), row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND employee_id = ? AND status = 'PENDING_APPROVAL' AND deleted_at IS NULL")) {
                    if (newApprover != null) ps.setObject(1, newApprover); else ps.setNull(1, Types.OTHER);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setObject(3, empId);
                    affected = ps.executeUpdate();
                }
            } else if ("ACTOR_DEACTIVATED".equals(eventType)) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.leave_applications SET assigned_approver_id = NULL, updated_at = now(), row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND assigned_approver_id = ? AND status = 'PENDING_APPROVAL' AND deleted_at IS NULL")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, empId);
                    affected = ps.executeUpdate();
                }
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("eventType", eventType);
            out.put("employeeId", empId.toString());
            out.put("affectedPendingApplications", affected);
            out.put("processed", true);
            return out;
        });
    }

    public Map<String, Object> getEmployeeSummaryBatch(Hrm02SecurityContext ctx, List<String> employeeIds) throws SQLException {
        if (employeeIds.size() > MAX_BATCH_SIZE) {
            throw new ProblemJson.ApiException(422, "HRM02_BATCH_LIMIT_EXCEEDED", "Unprocessable Entity",
                    "Maximum batch size is " + MAX_BATCH_SIZE);
        }
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            int year = LocalDate.now().getYear();
            for (String raw : employeeIds) {
                UUID empId = optUuid(raw);
                if (empId == null) continue;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COALESCE(SUM(opening_days + allocated_days + adjustment_days + restored_days - consumed_days - reserved_days - lapsed_days), 0) AS total_avail " +
                        "FROM hrm.employee_leave_balances WHERE tenant_id = ? AND employee_id = ? AND leave_period_year = ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, empId);
                    ps.setInt(3, year);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            Map<String, Object> m = new LinkedHashMap<>();
                            m.put("employeeRef", empId.toString());
                            m.put("totalAvailableDays", rs.getDouble("total_avail"));
                            items.add(m);
                        }
                    }
                }
            }
            return wrapItems(items);
        });
    }

    // =========================================================================
    // Private Persistence & Scope Helpers
    // =========================================================================

    private Map<String, Object> allocateSingleTx(Connection conn, Hrm02SecurityContext ctx, UUID empId, UUID ltId,
                                                 UUID policyId, int year, double days, String entryType, String note) throws SQLException {
        UUID policyVerId = null;
        if (policyId != null) {
            Map<String, Object> pol = loadPolicyById(conn, ctx.getTenantId(), policyId);
            if (pol != null && pol.get("currentVersionId") != null) {
                policyVerId = UUID.fromString((String) pol.get("currentVersionId"));
            }
        }
        UUID entId = null;
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.leave_entitlements (id, tenant_id, employee_id, leave_type_id, policy_id, policy_version_id, calendar_year, entitled_days, created_by) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                "ON CONFLICT (tenant_id, employee_id, leave_type_id, calendar_year) WHERE deleted_at IS NULL " +
                "DO NOTHING RETURNING id")) {
            ps.setObject(1, UUID.randomUUID());
            ps.setObject(2, ctx.getTenantId());
            ps.setObject(3, empId);
            ps.setObject(4, ltId);
            if (policyId != null) ps.setObject(5, policyId); else ps.setNull(5, Types.OTHER);
            if (policyVerId != null) ps.setObject(6, policyVerId); else ps.setNull(6, Types.OTHER);
            ps.setInt(7, year);
            ps.setDouble(8, days);
            ps.setObject(9, ctx.getUserId());
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) entId = UUID.fromString(rs.getString("id")); }
        }
        if (entId == null) {
            throw new ProblemJson.ApiException(409, "HRM02_DUPLICATE_ALLOCATION", "Conflict",
                    "Entitlement already allocated for this employee, leave type, and period.");
        }

        Map<String, Object> bal = ensureAndLockBalance(conn, ctx.getTenantId(), empId, ltId, year);
        double beforeAvail = (Double) bal.get("available");
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE hrm.employee_leave_balances SET allocated_days = allocated_days + ?, updated_at = now(), row_version = row_version + 1 " +
                "WHERE id = ? AND tenant_id = ?")) {
            ps.setDouble(1, days);
            ps.setObject(2, UUID.fromString((String) bal.get("id")));
            ps.setObject(3, ctx.getTenantId());
            ps.executeUpdate();
        }
        insertLedgerEntry(conn, ctx, empId, ltId, null, entryType, days, beforeAvail,
                LeaveCalculationEngine.round2(beforeAvail + days), "ENTITLEMENT_ALLOCATED", note, null);
        emitOutbox(conn, ctx, "LEAVE_ENTITLEMENT", entId, "LeaveEntitlementAllocated",
                "{\"employeeId\":\"" + empId + "\",\"leaveTypeId\":\"" + ltId + "\",\"days\":" + days + "}");
        recordAudit(conn, ctx, ctx.getCollegeId(), "HRM02_ENTITLEMENT_ALLOCATED", "LEAVE_ENTITLEMENT", entId,
                "{\"employeeId\":\"" + empId + "\",\"days\":" + days + "}");
        return loadSingleBalance(conn, ctx.getTenantId(), empId, ltId, year);
    }

    private void insertPolicyVersionAndRule(Connection conn, Hrm02SecurityContext ctx, UUID policyId, UUID versionId, UUID ruleId,
                                            int versionNum, String snapshotJson, LocalDate effFrom, String freq,
                                            double annualQuota, boolean probationEligible, double carryCap) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.leave_policy_versions (id, tenant_id, policy_id, version_number, rules_snapshot, effective_from, published_by) " +
                "VALUES (?, ?, ?, ?, ?::jsonb, ?, ?)")) {
            ps.setObject(1, versionId);
            ps.setObject(2, ctx.getTenantId());
            ps.setObject(3, policyId);
            ps.setInt(4, versionNum);
            ps.setString(5, snapshotJson);
            ps.setDate(6, Date.valueOf(effFrom));
            ps.setObject(7, ctx.getUserId());
            ps.executeUpdate();
        }
        String mappedFreq = "MONTHLY".equals(freq) ? "MONTHLY" : ("NONE".equals(freq) ? "NONE" : "ANNUAL_UPFRONT");
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.leave_entitlement_rules (id, tenant_id, policy_version_id, accrual_frequency, annual_quota, probation_eligible, carry_forward_cap, created_by) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setObject(1, ruleId);
            ps.setObject(2, ctx.getTenantId());
            ps.setObject(3, versionId);
            ps.setString(4, mappedFreq);
            ps.setDouble(5, annualQuota);
            ps.setBoolean(6, probationEligible);
            ps.setDouble(7, carryCap);
            ps.setObject(8, ctx.getUserId());
            ps.executeUpdate();
        }
    }

    private Map<String, Object> ensureAndLockBalance(Connection conn, UUID tenantId, UUID empId, UUID ltId, int year) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.employee_leave_balances (tenant_id, employee_id, leave_type_id, leave_period_year) " +
                "VALUES (?, ?, ?, ?) ON CONFLICT (tenant_id, employee_id, leave_type_id, leave_period_year) DO NOTHING")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, empId);
            ps.setObject(3, ltId);
            ps.setInt(4, year);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT b.id, b.employee_id, b.leave_type_id, lt.code AS leave_type_code, lt.name AS leave_type_name, lt.is_paid, " +
                "b.leave_period_year, b.opening_days, b.allocated_days, b.adjustment_days, b.restored_days, " +
                "b.consumed_days, b.reserved_days, b.lapsed_days, b.row_version " +
                "FROM hrm.employee_leave_balances b JOIN hrm.leave_types lt ON lt.id = b.leave_type_id " +
                "WHERE b.tenant_id = ? AND b.employee_id = ? AND b.leave_type_id = ? AND b.leave_period_year = ? FOR UPDATE OF b")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, empId);
            ps.setObject(3, ltId);
            ps.setInt(4, year);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapBalance(rs);
            }
        }
        throw new ProblemJson.ApiException(500, "HRM02_BALANCE_LOCK_FAILED", "Internal Server Error", "Failed to lock balance row.");
    }

    private Map<String, Object> loadSingleBalance(Connection conn, UUID tenantId, UUID empId, UUID ltId, int year) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT b.id, b.employee_id, b.leave_type_id, lt.code AS leave_type_code, lt.name AS leave_type_name, lt.is_paid, " +
                "b.leave_period_year, b.opening_days, b.allocated_days, b.adjustment_days, b.restored_days, " +
                "b.consumed_days, b.reserved_days, b.lapsed_days, b.row_version " +
                "FROM hrm.employee_leave_balances b JOIN hrm.leave_types lt ON lt.id = b.leave_type_id " +
                "WHERE b.tenant_id = ? AND b.employee_id = ? AND b.leave_type_id = ? AND b.leave_period_year = ?")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, empId);
            ps.setObject(3, ltId);
            ps.setInt(4, year);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapBalance(rs);
            }
        }
        return null;
    }

    private UUID insertLedgerEntry(Connection conn, Hrm02SecurityContext ctx, UUID empId, UUID ltId, UUID appId,
                                   String entryType, double days, double before, double after,
                                   String reasonCode, String note, String evidenceRef) throws SQLException {
        UUID id = UUID.randomUUID();
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.leave_ledger (id, tenant_id, employee_id, leave_type_id, application_id, entry_type, days, " +
                "effective_date, balance_before, balance_after, reason_code, note, correlation_id, evidence_ref, created_by) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, CURRENT_DATE, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setObject(1, id);
            ps.setObject(2, ctx.getTenantId());
            ps.setObject(3, empId);
            ps.setObject(4, ltId);
            if (appId != null) ps.setObject(5, appId); else ps.setNull(5, Types.OTHER);
            ps.setString(6, entryType);
            ps.setDouble(7, days);
            ps.setDouble(8, before);
            ps.setDouble(9, after);
            ps.setString(10, reasonCode);
            ps.setString(11, note);
            ps.setString(12, ctx.getCorrelationId());
            ps.setString(13, evidenceRef);
            ps.setObject(14, ctx.getUserId());
            ps.executeUpdate();
        }
        return id;
    }

    private void appendHistory(Connection conn, Hrm02SecurityContext ctx, UUID appId, String fromStatus, String toStatus,
                               String action, UUID delegatedFrom, String note) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.leave_history (tenant_id, application_id, from_status, to_status, action, actor_id, delegated_from_actor_id, note, correlation_id) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, appId);
            ps.setString(3, fromStatus);
            ps.setString(4, toStatus);
            ps.setString(5, action);
            ps.setObject(6, ctx.getUserId());
            if (delegatedFrom != null) ps.setObject(7, delegatedFrom); else ps.setNull(7, Types.OTHER);
            ps.setString(8, note);
            ps.setString(9, ctx.getCorrelationId());
            ps.executeUpdate();
        }
    }

    private void replaceApplicationDays(Connection conn, Hrm02SecurityContext ctx, UUID appId,
                                        List<LeaveCalculationEngine.DayBreakdown> days) throws SQLException {
        for (LeaveCalculationEngine.DayBreakdown d : days) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.leave_application_days (tenant_id, application_id, leave_date, day_fraction, is_holiday, half_day_slot, is_weekly_off, is_sandwich_counted, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, appId);
                ps.setDate(3, Date.valueOf(d.date));
                ps.setDouble(4, d.fraction > 0 ? d.fraction : 1.0);
                ps.setBoolean(5, d.isHoliday);
                ps.setString(6, d.halfDaySlot);
                ps.setBoolean(7, d.isWeeklyOff);
                ps.setBoolean(8, d.isSandwichCounted);
                ps.setObject(9, ctx.getUserId());
                ps.executeUpdate();
            }
        }
    }

    private UUID resolveCurrentEmployeeId(Connection conn, Hrm02SecurityContext ctx) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT e.id FROM hrm.employees e JOIN iam.user_profiles up ON up.person_id = e.person_id " +
                "WHERE e.tenant_id = ? AND up.id = ? AND e.deleted_at IS NULL AND up.deleted_at IS NULL LIMIT 1")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, ctx.getUserId());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return UUID.fromString(rs.getString("id"));
            }
        }
        return null;
    }

    private UUID resolveInitialApprover(Connection conn, Hrm02SecurityContext ctx, UUID empId, Map<String, Object> empCtx) throws SQLException {
        if (ctx.isPrincipal()) {
            // Principal's own leave is approved outside the system (management/trustees); HR Manager only records it.
            return null;
        }
        UUID deptId = optUuid((String) empCtx.get("departmentId"));
        UUID collegeId = optUuid((String) empCtx.get("collegeId"));
        // HOD, HR Manager (R17), HR Officer (R18), or unassigned-dept staff -> route to Principal (R05)
        boolean routeDirectToPrincipal = ctx.isHod() || ctx.isHrManager() || ctx.isHrOfficer() || deptId == null;
        if (!routeDirectToPrincipal) {
            // Check active delegation for department first, else HOD
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT delegate_id FROM hrm.leave_delegations WHERE tenant_id = ? AND scope_type = 'DEPARTMENT' AND scope_ref_id = ? " +
                    "AND revoked_at IS NULL AND valid_from <= CURRENT_DATE AND valid_to >= CURRENT_DATE ORDER BY created_at DESC LIMIT 1")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, deptId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        UUID del = UUID.fromString(rs.getString("delegate_id"));
                        if (!del.equals(ctx.getUserId())) return del;
                    }
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT ra.user_id FROM iam.role_assignments ra JOIN iam.roles r ON r.id = ra.role_id " +
                    "WHERE ra.tenant_id = ? AND r.code = 'HOD' AND ra.department_id = ? AND ra.deleted_at IS NULL AND ra.user_id <> ? LIMIT 1")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, deptId);
                ps.setObject(3, ctx.getUserId());
                try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return UUID.fromString(rs.getString("user_id")); }
            }
        }
        // Fallback to Principal (R05) in college/tenant (never HR Manager, never self)
        if (collegeId != null) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT ra.user_id FROM iam.role_assignments ra JOIN iam.roles r ON r.id = ra.role_id " +
                    "WHERE ra.tenant_id = ? AND r.code = 'PRINCIPAL' AND ra.deleted_at IS NULL AND ra.user_id <> ? LIMIT 1")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, ctx.getUserId());
                try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return UUID.fromString(rs.getString("user_id")); }
            }
        }
        return null;
    }

    private UUID checkActiveDelegation(Connection conn, Hrm02SecurityContext ctx, UUID deptId, UUID collegeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT delegator_id FROM hrm.leave_delegations WHERE tenant_id = ? AND delegate_id = ? " +
                "AND (scope_ref_id = ? OR scope_ref_id = ?) AND revoked_at IS NULL " +
                "AND valid_from <= CURRENT_DATE AND valid_to >= CURRENT_DATE ORDER BY created_at DESC LIMIT 1")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, ctx.getUserId());
            ps.setObject(3, deptId != null ? deptId : UUID.fromString("00000000-0000-0000-0000-000000000000"));
            ps.setObject(4, collegeId != null ? collegeId : UUID.fromString("00000000-0000-0000-0000-000000000000"));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return UUID.fromString(rs.getString("delegator_id"));
            }
        }
        return null;
    }

    private Set<LocalDate> loadHolidaysForCollege(Connection conn, UUID tenantId, UUID collegeId, LocalDate from, LocalDate to) throws SQLException {
        Set<LocalDate> set = new HashSet<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT holiday_date FROM hrm.holiday_calendars WHERE tenant_id = ? AND deleted_at IS NULL AND is_active = true " +
                "AND (college_id IS NULL OR college_id = ?) AND holiday_date BETWEEN ? AND ?")) {
            ps.setObject(1, tenantId);
            if (collegeId != null) ps.setObject(2, collegeId); else ps.setNull(2, Types.OTHER);
            ps.setDate(3, Date.valueOf(from));
            ps.setDate(4, Date.valueOf(to));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) set.add(rs.getDate("holiday_date").toLocalDate());
            }
        }
        return set;
    }

    private void emitOutbox(Connection conn, Hrm02SecurityContext ctx, String aggregateType, UUID aggregateId,
                            String eventType, String payloadJson) throws SQLException {
        OutboxHeaders headers = OutboxHeaders.builder()
                .correlationId(ctx.getCorrelationId())
                .causationId(ctx.getCorrelationId())
                .actorId(ctx.getUserId().toString())
                .addHeader("roleCode", ctx.getRoleCode())
                .addHeader("tenantId", ctx.getTenantId().toString())
                .build();
        OutboxEvent evt = OutboxEvent.builder()
                .tenantId(ctx.getTenantId())
                .service("hrm-02-leave-management-service")
                .aggregateType(aggregateType)
                .aggregateId(aggregateId)
                .eventType(eventType)
                .payload(payloadJson)
                .headers(headers)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        outboxRepo.save(conn, evt);
    }

    private void recordAudit(Connection conn, Hrm02SecurityContext ctx, UUID collegeId, String action,
                             String resourceType, UUID resourceId, String detailJson) {
        try {
            AuditRecord rec = new AuditRecord.Builder()
                    .tenantId(ctx.getTenantId())
                    .collegeId(collegeId)
                    .action(action)
                    .principalId(ctx.getUserId())
                    .principalType(ctx.getRoleCode())
                    .resourceType(resourceType)
                    .resourceId(resourceId)
                    .status("SUCCESS")
                    .severity("INFO")
                    .detailJson(detailJson)
                    .correlationId(ctx.getCorrelationId())
                    .build();
            auditRepo.appendAuditEvent(conn, rec);
        } catch (Exception ex) {
            logger.warn("Audit insert warning action={} corr={}: {}", action, ctx.getCorrelationId(), ex.getMessage());
        }
    }

    private Map<String, Object> getLeaveTypeById(Connection conn, UUID tenantId, UUID id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, code, name, is_paid, is_encashable, requires_document, gender_restriction, unit, " +
                "is_active, half_day_enabled, attachment_threshold_days, is_duty_leave, row_version " +
                "FROM hrm.leave_types WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, id);
            ps.setObject(2, tenantId);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return mapLeaveType(rs); }
        }
        return null;
    }

    private Map<String, Object> loadPolicyById(Connection conn, UUID tenantId, UUID id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT p.id, p.leave_type_id, p.name, p.applies_to::text, p.annual_quota, p.accrual_type, " +
                "p.carry_forward_limit, p.max_consecutive_days, p.min_notice_days, p.sandwich_rule, " +
                "p.effective_from, p.effective_to, p.is_active, p.current_version_id, p.allow_negative_balance, " +
                "p.allow_lwp_fallback, p.allow_overlap, p.backdate_limit_days, p.blackout_windows::text, p.row_version, " +
                "lt.code AS leave_type_code, lt.name AS leave_type_name " +
                "FROM hrm.leave_policies p JOIN hrm.leave_types lt ON lt.id = p.leave_type_id " +
                "WHERE p.id = ? AND p.tenant_id = ? AND p.deleted_at IS NULL")) {
            ps.setObject(1, id);
            ps.setObject(2, tenantId);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return mapPolicy(rs); }
        }
        return null;
    }

    private Map<String, Object> findActivePolicyForType(Connection conn, UUID tenantId, UUID leaveTypeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT p.id, p.leave_type_id, p.name, p.applies_to::text, p.annual_quota, p.accrual_type, " +
                "p.carry_forward_limit, p.max_consecutive_days, p.min_notice_days, p.sandwich_rule, " +
                "p.effective_from, p.effective_to, p.is_active, p.current_version_id, p.allow_negative_balance, " +
                "p.allow_lwp_fallback, p.allow_overlap, p.backdate_limit_days, p.blackout_windows::text, p.row_version, " +
                "lt.code AS leave_type_code, lt.name AS leave_type_name " +
                "FROM hrm.leave_policies p JOIN hrm.leave_types lt ON lt.id = p.leave_type_id " +
                "WHERE p.tenant_id = ? AND p.leave_type_id = ? AND p.is_active = true AND p.deleted_at IS NULL " +
                "ORDER BY p.effective_from DESC LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, leaveTypeId);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return mapPolicy(rs); }
        }
        return null;
    }

    private Map<String, Object> requireApplicationRow(Connection conn, UUID tenantId, UUID appId) throws SQLException {
        Map<String, Object> row = loadApplicationRaw(conn, tenantId, appId);
        if (row == null) throw new ProblemJson.ApiException(404, "HRM02_APP_NOT_FOUND", "Not Found", "Leave application not found.");
        return row;
    }

    private Map<String, Object> loadApplicationRaw(Connection conn, UUID tenantId, UUID appId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT a.id, a.employee_id, a.leave_type_id, lt.code AS leave_type_code, lt.name AS leave_type_name, " +
                "a.policy_version_id, a.from_date, a.to_date, " +
                "GREATEST(0, a.total_days - COALESCE((SELECT SUM(m.restored_days) FROM hrm.leave_cancellations_modifications m WHERE m.application_id = a.id AND m.tenant_id = a.tenant_id), 0)) AS total_days, " +
                "a.half_day_slot, a.reason, a.document_ref_id, " +
                "a.status, a.on_behalf_by_actor_id, a.assigned_approver_id, a.attendance_conflict_flag, a.row_version, a.created_at, " +
                "e.employee_no, e.college_id AS employee_college_id, e.department_id AS employee_department_id, p.display_name AS employee_name " +
                "FROM hrm.leave_applications a " +
                "JOIN hrm.leave_types lt ON lt.id = a.leave_type_id " +
                "LEFT JOIN hrm.employees e ON e.id = a.employee_id " +
                "LEFT JOIN core.persons p ON p.id = e.person_id " +
                "WHERE a.id = ? AND a.tenant_id = ? AND a.deleted_at IS NULL")) {
            ps.setObject(1, appId);
            ps.setObject(2, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getString("id"));
                m.put("employeeId", rs.getString("employee_id"));
                m.put("employeeNo", rs.getString("employee_no"));
                m.put("employeeName", rs.getString("employee_name"));
                m.put("employeeCollegeId", rs.getString("employee_college_id"));
                m.put("employeeDepartmentId", rs.getString("employee_department_id"));
                m.put("leaveTypeId", rs.getString("leave_type_id"));
                m.put("leaveTypeCode", rs.getString("leave_type_code"));
                m.put("leaveTypeName", rs.getString("leave_type_name"));
                m.put("policyVersionId", rs.getString("policy_version_id"));
                m.put("fromDate", rs.getString("from_date"));
                m.put("toDate", rs.getString("to_date"));
                m.put("totalDays", rs.getDouble("total_days"));
                m.put("halfDaySlot", rs.getString("half_day_slot"));
                m.put("reason", rs.getString("reason"));
                m.put("documentRefId", rs.getString("document_ref_id"));
                m.put("status", rs.getString("status"));
                m.put("onBehalfByActorId", rs.getString("on_behalf_by_actor_id"));
                m.put("assignedApproverId", rs.getString("assigned_approver_id"));
                m.put("attendanceConflictFlag", rs.getBoolean("attendance_conflict_flag"));
                m.put("rowVersion", rs.getInt("row_version"));
                m.put("createdAt", rs.getString("created_at"));
                return m;
            }
        }
    }

    private Map<String, Object> loadApplicationById(Connection conn, Hrm02SecurityContext ctx, UUID appId) throws SQLException {
        Map<String, Object> m = requireApplicationRow(conn, ctx.getTenantId(), appId);
        if (ctx.isCollegeAdmin()) {
            m.remove("reason");
            m.remove("documentRefId");
        }
        return m;
    }

    private Map<String, Object> projectApplication(ResultSet rs, Hrm02SecurityContext ctx) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getString("id"));
        m.put("employeeId", rs.getString("employee_id"));
        m.put("employeeNo", rs.getString("employee_no"));
        m.put("employeeName", rs.getString("employee_name"));
        m.put("leaveTypeId", rs.getString("leave_type_id"));
        m.put("leaveTypeCode", rs.getString("leave_type_code"));
        m.put("leaveTypeName", rs.getString("leave_type_name"));
        m.put("policyVersionId", rs.getString("policy_version_id"));
        m.put("fromDate", rs.getString("from_date"));
        m.put("toDate", rs.getString("to_date"));
        m.put("totalDays", rs.getDouble("total_days"));
        m.put("halfDaySlot", rs.getString("half_day_slot"));
        if (!ctx.isCollegeAdmin()) {
            m.put("reason", rs.getString("reason"));
            m.put("documentRefId", rs.getString("document_ref_id"));
        }
        m.put("status", rs.getString("status"));
        m.put("onBehalfByActorId", rs.getString("on_behalf_by_actor_id"));
        m.put("assignedApproverId", rs.getString("assigned_approver_id"));
        m.put("attendanceConflictFlag", rs.getBoolean("attendance_conflict_flag"));
        m.put("rowVersion", rs.getInt("row_version"));
        m.put("createdAt", rs.getString("created_at"));
        return m;
    }

    private static Map<String, Object> mapLeaveType(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getString("id"));
        m.put("code", rs.getString("code"));
        m.put("name", rs.getString("name"));
        m.put("isPaid", rs.getBoolean("is_paid"));
        m.put("isEncashable", rs.getBoolean("is_encashable"));
        m.put("requiresDocument", rs.getBoolean("requires_document"));
        m.put("genderRestriction", rs.getString("gender_restriction"));
        m.put("unit", rs.getString("unit"));
        m.put("isActive", rs.getBoolean("is_active"));
        m.put("halfDayEnabled", rs.getBoolean("half_day_enabled"));
        m.put("attachmentThresholdDays", rs.getObject("attachment_threshold_days") != null ? rs.getDouble("attachment_threshold_days") : null);
        m.put("isDutyLeave", rs.getBoolean("is_duty_leave"));
        m.put("rowVersion", rs.getInt("row_version"));
        return m;
    }

    private static Map<String, Object> mapPolicy(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getString("id"));
        m.put("leaveTypeId", rs.getString("leave_type_id"));
        m.put("leaveTypeCode", rs.getString("leave_type_code"));
        m.put("leaveTypeName", rs.getString("leave_type_name"));
        m.put("name", rs.getString("name"));
        m.put("annualQuota", rs.getObject("annual_quota") != null ? rs.getDouble("annual_quota") : 0.0);
        m.put("accrualType", rs.getString("accrual_type"));
        m.put("carryForwardLimit", rs.getObject("carry_forward_limit") != null ? rs.getDouble("carry_forward_limit") : 0.0);
        m.put("maxConsecutiveDays", rs.getObject("max_consecutive_days") != null ? rs.getDouble("max_consecutive_days") : null);
        m.put("minNoticeDays", rs.getObject("min_notice_days"));
        m.put("sandwichRule", rs.getBoolean("sandwich_rule"));
        m.put("effectiveFrom", rs.getString("effective_from"));
        m.put("isActive", rs.getBoolean("is_active"));
        m.put("currentVersionId", rs.getString("current_version_id"));
        m.put("allowNegativeBalance", rs.getBoolean("allow_negative_balance"));
        m.put("allowLwpFallback", rs.getBoolean("allow_lwp_fallback"));
        m.put("allowOverlap", rs.getBoolean("allow_overlap"));
        m.put("backdateLimitDays", rs.getInt("backdate_limit_days"));
        m.put("rowVersion", rs.getInt("row_version"));
        return m;
    }

    private static Map<String, Object> mapBalance(ResultSet rs) throws SQLException {
        double opening = rs.getDouble("opening_days");
        double allocated = rs.getDouble("allocated_days");
        double adj = rs.getDouble("adjustment_days");
        double restored = rs.getDouble("restored_days");
        double consumed = rs.getDouble("consumed_days");
        double reserved = rs.getDouble("reserved_days");
        double lapsed = rs.getDouble("lapsed_days");
        double avail = LeaveCalculationEngine.computeAvailableBalance(opening, allocated, adj, restored, consumed, reserved, lapsed);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getString("id"));
        m.put("employeeId", rs.getString("employee_id"));
        m.put("leaveTypeId", rs.getString("leave_type_id"));
        m.put("leaveTypeCode", rs.getString("leave_type_code"));
        m.put("leaveTypeName", rs.getString("leave_type_name"));
        m.put("isPaid", rs.getBoolean("is_paid"));
        m.put("year", rs.getInt("leave_period_year"));
        m.put("opening", opening);
        m.put("allocated", allocated);
        m.put("adjustments", adj);
        m.put("restored", restored);
        m.put("consumed", consumed);
        m.put("reserved", reserved);
        m.put("lapsed", lapsed);
        m.put("available", avail);
        m.put("rowVersion", rs.getInt("row_version"));
        return m;
    }

    private Map<String, Object> findIdempotency(Connection conn, UUID tenantId, String key, String method, String path) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT response_body::text AS body FROM hrm.leave_idempotency_keys " +
                "WHERE tenant_id = ? AND idempotency_key = ? AND request_method = ? AND request_path = ? LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setString(2, key);
            ps.setString(3, method);
            ps.setString(4, path);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return JsonUtil.parseObject(rs.getString("body")); }
        }
        return null;
    }

    private void saveIdempotency(Connection conn, Hrm02SecurityContext ctx, String key, String method, String path,
                                 String reqJson, int status, Map<String, Object> resp) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.leave_idempotency_keys (tenant_id, idempotency_key, actor_id, request_method, request_path, request_hash, response_status, response_body) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb) ON CONFLICT DO NOTHING")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setString(2, key);
            ps.setObject(3, ctx.getUserId());
            ps.setString(4, method);
            ps.setString(5, path);
            ps.setString(6, sha256Hex(reqJson));
            ps.setInt(7, status);
            ps.setString(8, JsonUtil.toJson(resp));
            ps.executeUpdate();
        }
    }

    private static void requireHrManager(Hrm02SecurityContext ctx, String msg) {
        if (!ctx.isHrManager()) throw new ProblemJson.ApiException(403, "HRM02_HR_MANAGER_REQUIRED", "Forbidden", msg);
    }

    private static void requireHrOperator(Hrm02SecurityContext ctx, String msg) {
        if (!ctx.isHrOperator()) throw new ProblemJson.ApiException(403, "HRM02_HR_OPERATOR_REQUIRED", "Forbidden", msg);
    }

    private static Map<String, Object> wrapItems(List<Map<String, Object>> items) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("count", items.size());
        return out;
    }

    private static String requireStr(Map<String, Object> m, String key, String code) {
        String v = JsonUtil.str(m, key);
        if (v == null || v.isEmpty()) throw new ProblemJson.ApiException(400, code, "Bad Request", "Missing required field: " + key);
        return v;
    }

    private static UUID requireUuid(Map<String, Object> m, String key, String code) {
        String v = requireStr(m, key, code);
        try { return UUID.fromString(v); } catch (IllegalArgumentException ex) {
            throw new ProblemJson.ApiException(400, code, "Bad Request", "Invalid UUID for field: " + key);
        }
    }

    private static UUID optUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try { return UUID.fromString(raw.trim()); } catch (IllegalArgumentException ex) { return null; }
    }

    private static boolean boolOr(Map<String, Object> m, String key, boolean fallback) {
        Boolean b = JsonUtil.bool(m, key);
        return b != null ? b : fallback;
    }

    private static double dblOr(Map<String, Object> m, String key, double fallback) {
        Double d = JsonUtil.dbl(m, key);
        return d != null ? d : fallback;
    }

    private static int intOr(Map<String, Object> m, String key, int fallback) {
        Integer i = JsonUtil.integer(m, key);
        return i != null ? i : fallback;
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        return b;
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] b = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Exception ex) {
            return "";
        }
    }
}
