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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Core domain service for HRM-07 Exit Management Service (:8121).
 * Gate G3 foundation: US-007 (Policies), US-008 (Clearance Units & Templates),
 * US-010 (Self-Service Resignation & Email OTP), US-011 (HR & R18 Intake across 10 types),
 * US-012 (IST Notice/Waiver/Buyout Engine), US-013 (14-state machine + append-only history),
 * and US-029 public verify-letter E1 lookup.
 */
public class Hrm07DomainService {

    private final Hrm07Database db;
    private volatile com.campx.hrm.exit.integration.Hrm07DownstreamClient downstreamClient;

    public Hrm07DomainService(Hrm07Database db) {
        this.db = db;
        this.downstreamClient = new com.campx.hrm.exit.integration.Hrm07DownstreamClient();
    }

    public Hrm07Database getDb() {
        return db;
    }

    public com.campx.hrm.exit.integration.Hrm07DownstreamClient getDownstreamClient() {
        return downstreamClient;
    }

    public void setDownstreamClient(com.campx.hrm.exit.integration.Hrm07DownstreamClient downstreamClient) {
        this.downstreamClient = downstreamClient != null
                ? downstreamClient
                : new com.campx.hrm.exit.integration.Hrm07DownstreamClient();
    }

    // =========================================================================
    // US-007 — Exit Policies (hrm07.policy.manage: R17 write; R18/R05/R08 read)
    // =========================================================================

    public Map<String, Object> getActivePolicy(final Hrm07SecurityContext ctx) {
        requireCanReadPolicy(ctx);
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> policy = loadActivePolicy(conn, ctx.getTenantId());
                if (policy == null) {
                    throw new ProblemJson.ApiException(404, "HRM07_POLICY_NOT_FOUND", "Not Found",
                            "No active exit policy configured for this tenant.");
                }
                return policy;
            }
        });
    }

    public Map<String, Object> upsertPolicy(final Hrm07SecurityContext ctx, final Map<String, Object> body) {
        if (!ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) holding hrm07.policy.manage may modify exit policies.");
        }
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                int nextVersion = 1;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COALESCE(MAX(version_no), 0) + 1 FROM hrm.exit_policies WHERE tenant_id = ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) nextVersion = rs.getInt(1);
                    }
                }

                // Mark prior active versions superseded
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_policies SET status = 'SUPERSEDED', updated_at = now(), updated_by = ? " +
                        "WHERE tenant_id = ? AND status = 'ACTIVE'")) {
                    upd.setObject(1, ctx.getUserId());
                    upd.setObject(2, ctx.getTenantId());
                    upd.executeUpdate();
                }

                Map<String, Object> cadreDays = JsonUtil.map(body, "cadreNoticeDays");
                if (cadreDays == null || cadreDays.isEmpty()) {
                    throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request",
                            "cadreNoticeDays map is required.");
                }
                String clockMode = JsonUtil.strOr(body, "noticeClockStartMode", "DAY_AFTER_SUBMISSION");
                if (!"DAY_AFTER_SUBMISSION".equals(clockMode) && !"DAY_AFTER_ACCEPTANCE".equals(clockMode)) {
                    throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request",
                            "Invalid noticeClockStartMode.");
                }
                boolean leaveExtends = Boolean.TRUE.equals(JsonUtil.bool(body, "leaveExtendsLwd"));
                int withdrawalCutoff = positiveOrDefault(JsonUtil.integer(body, "withdrawalCutoffDays"), 3);
                int approverSla = Math.max(1, positiveOrDefault(JsonUtil.integer(body, "approverSlaWorkingDays"), 5));
                int revHour = positiveOrDefault(JsonUtil.integer(body, "revocationHourIst"), 18);
                if (revHour < 0 || revHour > 23) {
                    throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request",
                            "revocationHourIst must be 0..23.");
                }
                boolean allowR17Death = body.containsKey("allowR17DeathInServiceConfirm")
                        ? Boolean.TRUE.equals(JsonUtil.bool(body, "allowR17DeathInServiceConfirm"))
                        : true;
                boolean isPlaceholder = Boolean.TRUE.equals(JsonUtil.bool(body, "isUnconfirmedPlaceholder"));
                LocalDate effectiveFrom = parseOptionalDate(JsonUtil.str(body, "effectiveFrom"));
                if (effectiveFrom == null) effectiveFrom = NoticeEngine.todayIst();

                UUID id = UUID.randomUUID();
                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO hrm.exit_policies (id, tenant_id, version_no, effective_from, cadre_notice_days_json, " +
                        "notice_clock_start_mode, timezone_id, leave_extends_lwd, withdrawal_cutoff_days, approver_sla_working_days, " +
                        "revocation_hour_ist, allow_r17_death_in_service_confirm, is_unconfirmed_placeholder, placeholder_flags_json, status, created_by) " +
                        "VALUES (?, ?, ?, ?, ?::jsonb, ?, 'Asia/Kolkata', ?, ?, ?, ?, ?, ?, ?::jsonb, 'ACTIVE', ?)")) {
                    ins.setObject(1, id);
                    ins.setObject(2, ctx.getTenantId());
                    ins.setInt(3, nextVersion);
                    ins.setDate(4, Date.valueOf(effectiveFrom));
                    ins.setString(5, JsonUtil.toJson(cadreDays));
                    ins.setString(6, clockMode);
                    ins.setBoolean(7, leaveExtends);
                    ins.setInt(8, withdrawalCutoff);
                    ins.setInt(9, approverSla);
                    ins.setInt(10, revHour);
                    ins.setBoolean(11, allowR17Death);
                    ins.setBoolean(12, isPlaceholder);
                    ins.setString(13, isPlaceholder ? "{\"status\":\"UNCONFIRMED_PLACEHOLDER\"}" : "{}");
                    ins.setObject(14, ctx.getUserId());
                    ins.executeUpdate();
                }

                writeAudit(conn, ctx, "HRM07_POLICY_UPDATED", "EXIT_POLICY", id, "SUCCESS",
                        "{\"versionNo\":" + nextVersion + ",\"isUnconfirmedPlaceholder\":" + isPlaceholder + "}");
                return loadActivePolicy(conn, ctx.getTenantId());
            }
        });
    }

    // =========================================================================
    // US-008 — Data-Driven Clearance Units & Templates (hrm07.policy.manage)
    // =========================================================================

    public Map<String, Object> listClearanceUnits(final Hrm07SecurityContext ctx) {
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, unit_code, unit_name, owning_role_code, owning_role_id, secondary_role_code, " +
                        "scope_level, applicability_rule_json::text, is_mandatory, display_order, status " +
                        "FROM hrm.exit_clearance_units WHERE tenant_id = ? ORDER BY display_order ASC, unit_code ASC")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("unitCode", rs.getString("unit_code"));
                            row.put("unitName", rs.getString("unit_name"));
                            row.put("owningRoleCode", rs.getString("owning_role_code"));
                            row.put("owningRoleId", rs.getString("owning_role_id"));
                            row.put("secondaryRoleCode", rs.getString("secondary_role_code"));
                            row.put("scopeLevel", rs.getString("scope_level"));
                            row.put("applicabilityRule", JsonUtil.parseAny(rs.getString(8)));
                            row.put("isMandatory", Boolean.valueOf(rs.getBoolean("is_mandatory")));
                            row.put("displayOrder", Integer.valueOf(rs.getInt("display_order")));
                            row.put("status", rs.getString("status"));
                            items.add(row);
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

    public Map<String, Object> upsertClearanceUnit(final Hrm07SecurityContext ctx, final Map<String, Object> body) {
        if (!ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) holding hrm07.policy.manage may configure clearance units.");
        }
        final String unitCode = requireNonBlank(JsonUtil.str(body, "unitCode"), "unitCode").toUpperCase(Locale.ROOT);
        final String unitName = requireNonBlank(JsonUtil.str(body, "unitName"), "unitName");
        final String owningRoleCode = requireNonBlank(JsonUtil.str(body, "owningRoleCode"), "owningRoleCode").toUpperCase(Locale.ROOT);
        final String owningRoleId = requireNonBlank(JsonUtil.str(body, "owningRoleId"), "owningRoleId").toUpperCase(Locale.ROOT);
        final String secondaryRoleCode = JsonUtil.str(body, "secondaryRoleCode");
        final String scopeLevel = JsonUtil.strOr(body, "scopeLevel", "CAMPUS").toUpperCase(Locale.ROOT);

        if ("IAM_OPERATOR".equals(owningRoleCode) || "R38".equals(owningRoleCode) || "R38".equals(owningRoleId)
                || (secondaryRoleCode != null && ("IAM_OPERATOR".equalsIgnoreCase(secondaryRoleCode) || "R38".equalsIgnoreCase(secondaryRoleCode)))) {
            throw new ProblemJson.ApiException(422, "HRM07_R38_PROHIBITED_SIGNATORY", "Unprocessable Entity",
                    "Provisioning / IAM Operator (R38) is strictly prohibited as an HRM-07 clearance signatory (HRM07-OD-13).");
        }
        if (!"CAMPUS".equals(scopeLevel) && !"DEPT".equals(scopeLevel)) {
            throw new ProblemJson.ApiException(400, "HRM07_VALIDATION_ERROR", "Bad Request", "scopeLevel must be CAMPUS or DEPT.");
        }

        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> appRule = JsonUtil.map(body, "applicabilityRule");
                String ruleJson = appRule == null ? "{\"allCadres\":true}" : JsonUtil.toJson(appRule);
                boolean mandatory = body.containsKey("isMandatory") ? Boolean.TRUE.equals(JsonUtil.bool(body, "isMandatory")) : true;
                int order = positiveOrDefault(JsonUtil.integer(body, "displayOrder"), 50);
                String status = JsonUtil.strOr(body, "status", "ACTIVE").toUpperCase(Locale.ROOT);

                UUID id = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.exit_clearance_units (id, tenant_id, unit_code, unit_name, owning_role_code, owning_role_id, " +
                        "secondary_role_code, scope_level, applicability_rule_json, is_mandatory, display_order, status, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?) " +
                        "ON CONFLICT (tenant_id, unit_code) DO UPDATE SET " +
                        "unit_name = EXCLUDED.unit_name, owning_role_code = EXCLUDED.owning_role_code, owning_role_id = EXCLUDED.owning_role_id, " +
                        "secondary_role_code = EXCLUDED.secondary_role_code, scope_level = EXCLUDED.scope_level, " +
                        "applicability_rule_json = EXCLUDED.applicability_rule_json, is_mandatory = EXCLUDED.is_mandatory, " +
                        "display_order = EXCLUDED.display_order, status = EXCLUDED.status, updated_at = now(), updated_by = ?, row_version = hrm.exit_clearance_units.row_version + 1 " +
                        "RETURNING id")) {
                    ps.setObject(1, id);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setString(3, unitCode);
                    ps.setString(4, unitName);
                    ps.setString(5, owningRoleCode);
                    ps.setString(6, owningRoleId);
                    ps.setString(7, secondaryRoleCode == null || secondaryRoleCode.isEmpty() ? null : secondaryRoleCode.toUpperCase(Locale.ROOT));
                    ps.setString(8, scopeLevel);
                    ps.setString(9, ruleJson);
                    ps.setBoolean(10, mandatory);
                    ps.setInt(11, order);
                    ps.setString(12, status);
                    ps.setObject(13, ctx.getUserId());
                    ps.setObject(14, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) id = (UUID) rs.getObject(1);
                    }
                }
                writeAudit(conn, ctx, "HRM07_CLEARANCE_UNIT_UPSERTED", "EXIT_CLEARANCE_UNIT", id, "SUCCESS",
                        "{\"unitCode\":\"" + unitCode + "\",\"owningRoleId\":\"" + owningRoleId + "\"}");
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", id.toString());
                out.put("unitCode", unitCode);
                out.put("unitName", unitName);
                out.put("owningRoleCode", owningRoleCode);
                out.put("owningRoleId", owningRoleId);
                out.put("scopeLevel", scopeLevel);
                out.put("status", status);
                return out;
            }
        });
    }

    public Map<String, Object> listTemplates(final Hrm07SecurityContext ctx) {
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, template_type, code, name, separation_types_json::text, version_no, schema_json::text, status " +
                        "FROM hrm.exit_templates WHERE tenant_id = ? ORDER BY template_type, code, version_no DESC")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("templateType", rs.getString("template_type"));
                            row.put("code", rs.getString("code"));
                            row.put("name", rs.getString("name"));
                            row.put("separationTypes", JsonUtil.parseAny(rs.getString(5)));
                            row.put("versionNo", Integer.valueOf(rs.getInt("version_no")));
                            row.put("schema", JsonUtil.parseAny(rs.getString(7)));
                            row.put("status", rs.getString("status"));
                            items.add(row);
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

    public Map<String, Object> upsertTemplate(final Hrm07SecurityContext ctx, final Map<String, Object> body) {
        if (!ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) holding hrm07.policy.manage may manage exit templates.");
        }
        final String templateType = requireNonBlank(JsonUtil.str(body, "templateType"), "templateType").toUpperCase(Locale.ROOT);
        final String code = requireNonBlank(JsonUtil.str(body, "code"), "code").toUpperCase(Locale.ROOT);
        final String name = requireNonBlank(JsonUtil.str(body, "name"), "name");
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                int versionNo = Math.max(1, positiveOrDefault(JsonUtil.integer(body, "versionNo"), 1));
                List<String> sepTypes = JsonUtil.stringList(body, "separationTypes");
                Map<String, Object> schema = JsonUtil.map(body, "schema");
                String status = JsonUtil.strOr(body, "status", "ACTIVE").toUpperCase(Locale.ROOT);
                UUID id = UUID.randomUUID();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.exit_templates (id, tenant_id, template_type, code, name, separation_types_json, version_no, schema_json, status, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?::jsonb, ?, ?) " +
                        "ON CONFLICT (tenant_id, template_type, code, version_no) DO UPDATE SET " +
                        "name = EXCLUDED.name, separation_types_json = EXCLUDED.separation_types_json, schema_json = EXCLUDED.schema_json, " +
                        "status = EXCLUDED.status, updated_at = now(), updated_by = ?, row_version = hrm.exit_templates.row_version + 1 " +
                        "RETURNING id")) {
                    ps.setObject(1, id);
                    ps.setObject(2, ctx.getTenantId());
                    ps.setString(3, templateType);
                    ps.setString(4, code);
                    ps.setString(5, name);
                    ps.setString(6, JsonUtil.toJson(sepTypes));
                    ps.setInt(7, versionNo);
                    ps.setString(8, schema == null ? "{}" : JsonUtil.toJson(schema));
                    ps.setString(9, status);
                    ps.setObject(10, ctx.getUserId());
                    ps.setObject(11, ctx.getUserId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) id = (UUID) rs.getObject(1);
                    }
                }
                writeAudit(conn, ctx, "HRM07_TEMPLATE_UPSERTED", "EXIT_TEMPLATE", id, "SUCCESS",
                        "{\"templateType\":\"" + templateType + "\",\"code\":\"" + code + "\"}");
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("id", id.toString());
                out.put("templateType", templateType);
                out.put("code", code);
                out.put("name", name);
                out.put("versionNo", Integer.valueOf(versionNo));
                out.put("status", status);
                return out;
            }
        });
    }

    // =========================================================================
    // US-012 — IST Notice, Waiver vs Buyout Preview
    // =========================================================================

    public Map<String, Object> previewNotice(final Hrm07SecurityContext ctx, final Map<String, Object> body) {
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> policy = loadActivePolicy(conn, ctx.getTenantId());
                if (policy == null) {
                    throw new ProblemJson.ApiException(404, "HRM07_POLICY_NOT_FOUND", "Not Found", "Active exit policy not found.");
                }
                String sepType = JsonUtil.strOr(body, "separationType", "RESIGNATION").toUpperCase(Locale.ROOT);
                String staffCat = JsonUtil.strOr(body, "staffCategory", "NON_TEACHING").toUpperCase(Locale.ROOT);
                @SuppressWarnings("unchecked")
                Map<String, Object> cadreMap = (Map<String, Object>) policy.get("cadreNoticeDays");
                int noticeDays = NoticeEngine.resolveCadreNoticeDays(cadreMap, staffCat);
                String clockMode = String.valueOf(policy.get("noticeClockStartMode"));
                boolean leaveExtends = Boolean.TRUE.equals(policy.get("leaveExtendsLwd"));

                LocalDate submissionDate = parseOptionalDate(JsonUtil.str(body, "submissionDate"));
                LocalDate acceptanceDate = parseOptionalDate(JsonUtil.str(body, "acceptanceDate"));
                LocalDate proposedLwd = parseOptionalDate(JsonUtil.str(body, "proposedLwd"));
                int leaveDays = positiveOrDefault(JsonUtil.integer(body, "noticeLeaveDays"), 0);
                int waivedDays = positiveOrDefault(JsonUtil.integer(body, "waivedDays"), 0);

                NoticeEngine.NoticeComputation comp = NoticeEngine.compute(
                        sepType, noticeDays, clockMode, submissionDate, acceptanceDate, proposedLwd,
                        leaveExtends, leaveDays, waivedDays
                );
                Map<String, Object> out = comp.toMap();
                out.put("isUnconfirmedPlaceholder", policy.get("isUnconfirmedPlaceholder"));
                return out;
            }
        });
    }

    // =========================================================================
    // US-010 — Employee Self-Service Resignation, Email OTP & Pre-Approval Cancel
    // =========================================================================

    public Map<String, Object> submitSelfResignation(final Hrm07SecurityContext ctx, final Map<String, Object> body, final String idempotencyKey) {
        if (ctx.isAuditor() || ctx.isServiceClient() || ctx.isPublicVerifyLetter()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Role " + ctx.getRoleCode() + " does not hold hrm07.self.exit.");
        }
        final UUID empId = ctx.getEmployeeId();
        if (empId == null) {
            throw new ProblemJson.ApiException(400, "HRM07_MISSING_EMPLOYEE", "Bad Request",
                    "Verified employeeId claim is required for self-service resignation.");
        }
        final UUID collegeId = ctx.getCollegeId() != null ? ctx.getCollegeId() : parseOptionalUuid(JsonUtil.str(body, "collegeId"));
        if (collegeId == null) {
            throw new ProblemJson.ApiException(400, "HRM07_MISSING_COLLEGE", "Bad Request", "collegeId is required.");
        }

        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                if (idempotencyKey != null && !idempotencyKey.isEmpty()) {
                    Map<String, Object> existing = findCaseByIdempotencyKey(conn, ctx.getTenantId(), idempotencyKey);
                    if (existing != null) return existing;
                }
                Map<String, Object> policy = loadActivePolicy(conn, ctx.getTenantId());
                if (policy == null) {
                    throw new ProblemJson.ApiException(422, "HRM07_POLICY_MISSING", "Unprocessable Entity",
                            "Tenant exit policy must be configured before initiating resignation.");
                }

                String staffCat = JsonUtil.strOr(body, "staffCategory", "NON_TEACHING").toUpperCase(Locale.ROOT);
                @SuppressWarnings("unchecked")
                Map<String, Object> cadreMap = (Map<String, Object>) policy.get("cadreNoticeDays");
                int noticeDays = NoticeEngine.resolveCadreNoticeDays(cadreMap, staffCat);
                String clockMode = String.valueOf(policy.get("noticeClockStartMode"));
                boolean leaveExtends = Boolean.TRUE.equals(policy.get("leaveExtendsLwd"));

                LocalDate todayIst = NoticeEngine.todayIst();
                LocalDate proposedLwd = parseOptionalDate(JsonUtil.str(body, "proposedLwd"));
                NoticeEngine.NoticeComputation comp = NoticeEngine.compute(
                        "RESIGNATION", noticeDays, clockMode, todayIst, null, proposedLwd, leaveExtends, 0, 0
                );

                boolean submitImmediately = !Boolean.TRUE.equals(JsonUtil.bool(body, "saveAsDraft"));
                // HOD (R08) own exit bypasses HOD review directly to PENDING_PRINCIPAL_APPROVAL (US-015)
                String initialStatus = !submitImmediately
                        ? ExitStateMachine.DRAFT
                        : (ctx.isHod() ? ExitStateMachine.PENDING_PRINCIPAL_APPROVAL : ExitStateMachine.SUBMITTED);

                String personalEmail = JsonUtil.str(body, "personalContactEmail");
                String otpHash = null;
                Timestamp otpExpires = null;
                if (personalEmail != null && !personalEmail.isEmpty()) {
                    String rawOtp = Hrm07SecurityMasker.generateSixDigitOtp();
                    otpHash = Hrm07SecurityMasker.sha256Hex(rawOtp);
                    otpExpires = Timestamp.from(Instant.now().plus(15, ChronoUnit.MINUTES));
                    // Record COMM-01 OTP delivery intent in sys.outbox_events (never log raw OTP in campx-logger)
                    Map<String, Object> otpIntent = new LinkedHashMap<String, Object>();
                    otpIntent.put("channel", "COMM-01");
                    otpIntent.put("template", "HRM07_PERSONAL_EMAIL_OTP");
                    otpIntent.put("maskedRecipient", Hrm07SecurityMasker.maskEmail(personalEmail));
                    otpIntent.put("otpHashSha256", otpHash);
                    otpIntent.put("expiresAt", otpExpires.toInstant().toString());
                    insertOutbox(conn, ctx.getTenantId(), "EXIT_OTP", ctx.getUserId(), "PersonalEmailOtpRequested", otpIntent);
                }

                UUID caseId = UUID.randomUUID();
                String caseNumber = "EXT-" + todayIst.getYear() + "-" + caseId.toString().substring(0, 8).toUpperCase(Locale.ROOT);
                UUID resDocRef = parseOptionalUuid(JsonUtil.str(body, "resignationLetterDocRef"));
                LocalDate doj = parseOptionalDate(JsonUtil.str(body, "dateOfJoining"));
                UUID deptId = ctx.getDepartmentId() != null ? ctx.getDepartmentId() : parseOptionalUuid(JsonUtil.str(body, "departmentId"));

                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO hrm.exit_cases (id, tenant_id, case_number, employee_id, employee_user_id, employee_no, " +
                        "college_id, department_id, staff_category, date_of_joining, separation_type, initiation_channel, " +
                        "initiator_user_id, initiator_role, status, rehire_eligible, reason_code, reason_summary, resignation_letter_doc_ref, " +
                        "personal_contact_email, personal_email_otp_hash, personal_email_otp_expires_at, personal_email_otp_verified, " +
                        "policy_id, policy_notice_days, submitted_date_ist, proposed_lwd, standard_lwd, buyout_recovery_days, " +
                        "idempotency_key, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'RESIGNATION', 'SELF_SERVICE', ?, ?, ?, 'YES', ?, ?, ?, ?, ?, ?, false, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    ins.setObject(1, caseId);
                    ins.setObject(2, ctx.getTenantId());
                    ins.setString(3, caseNumber);
                    ins.setObject(4, empId);
                    ins.setObject(5, ctx.getUserId());
                    ins.setString(6, JsonUtil.str(body, "employeeNo"));
                    ins.setObject(7, collegeId);
                    ins.setObject(8, deptId);
                    ins.setString(9, staffCat);
                    ins.setDate(10, doj == null ? null : Date.valueOf(doj));
                    ins.setObject(11, ctx.getUserId());
                    ins.setString(12, ctx.getRoleCode());
                    ins.setString(13, initialStatus);
                    ins.setString(14, JsonUtil.str(body, "reasonCode"));
                    ins.setString(15, JsonUtil.str(body, "reasonSummary"));
                    ins.setObject(16, resDocRef);
                    ins.setString(17, personalEmail);
                    ins.setString(18, otpHash);
                    ins.setTimestamp(19, otpExpires);
                    ins.setObject(20, UUID.fromString(String.valueOf(policy.get("id"))));
                    ins.setInt(21, comp.policyNoticeDays);
                    ins.setDate(22, Date.valueOf(todayIst));
                    ins.setDate(23, Date.valueOf(comp.effectiveLwd));
                    ins.setDate(24, Date.valueOf(comp.standardLwd));
                    ins.setInt(25, comp.buyoutRecoveryDays);
                    ins.setString(26, idempotencyKey);
                    ins.setObject(27, ctx.getUserId());
                    ins.executeUpdate();
                } catch (SQLException ex) {
                    if ("23505".equals(ex.getSQLState())) {
                        throw new ProblemJson.ApiException(409, "ACTIVE_EXIT_EXISTS", "Conflict",
                                "An active exit case already exists for this employee.");
                    }
                    throw ex;
                }

                writeStageHistory(conn, ctx, caseId, null, initialStatus, "SELF_RESIGNATION_" + initialStatus,
                        "Employee initiated voluntary resignation");
                writeAudit(conn, ctx, "HRM07_SELF_RESIGNATION_CREATED", "EXIT_CASE", caseId, "SUCCESS",
                        "{\"caseNumber\":\"" + caseNumber + "\",\"status\":\"" + initialStatus + "\"}");
                return loadCaseById(conn, ctx, caseId);
            }
        });
    }

    public Map<String, Object> verifyPersonalEmailOtp(final Hrm07SecurityContext ctx, final UUID caseId, final Map<String, Object> body) {
        final String otp = requireNonBlank(JsonUtil.str(body, "otp"), "otp");
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                String storedHash = null;
                Timestamp expiresAt = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT employee_user_id, personal_email_otp_hash, personal_email_otp_expires_at " +
                        "FROM hrm.exit_cases WHERE tenant_id = ? AND id = ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, caseId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ProblemJson.ApiException(404, "HRM07_CASE_NOT_FOUND", "Not Found", "Exit case not found.");
                        }
                        UUID owner = (UUID) rs.getObject("employee_user_id");
                        if (owner != null && !owner.equals(ctx.getUserId())) {
                            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden", "Only the separating employee may verify their email OTP.");
                        }
                        storedHash = rs.getString("personal_email_otp_hash");
                        expiresAt = rs.getTimestamp("personal_email_otp_expires_at");
                    }
                }
                if (storedHash == null || expiresAt == null || expiresAt.toInstant().isBefore(Instant.now())) {
                    throw new ProblemJson.ApiException(422, "HRM07_OTP_EXPIRED", "Unprocessable Entity", "Email OTP is missing or expired.");
                }
                String candidateHash = Hrm07SecurityMasker.sha256Hex(otp);
                if (!Hrm07SecurityMasker.constantTimeEquals(storedHash, candidateHash)) {
                    throw new ProblemJson.ApiException(422, "HRM07_OTP_INVALID", "Unprocessable Entity", "Invalid email OTP.");
                }
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET personal_email_otp_verified = true, personal_email_otp_hash = NULL, " +
                        "updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                    upd.setObject(1, ctx.getUserId());
                    upd.setObject(2, ctx.getTenantId());
                    upd.setObject(3, caseId);
                    upd.executeUpdate();
                }
                writeAudit(conn, ctx, "HRM07_PERSONAL_EMAIL_VERIFIED", "EXIT_CASE", caseId, "SUCCESS", "{}");
                return loadCaseById(conn, ctx, caseId);
            }
        });
    }

    public Map<String, Object> getMyExitCases(final Hrm07SecurityContext ctx) {
        if (ctx.isAuditor() || ctx.isServiceClient() || ctx.isPublicVerifyLetter()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden", "Role does not hold hrm07.self.exit.");
        }
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT * FROM hrm.exit_cases WHERE tenant_id = ? AND (employee_user_id = ? OR employee_id = ?) ORDER BY created_at DESC")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, ctx.getUserId());
                    ps.setObject(3, ctx.getEmployeeId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) items.add(mapCaseRow(rs, ctx));
                    }
                }
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("items", items);
                out.put("total", Integer.valueOf(items.size()));
                return out;
            }
        });
    }

    // =========================================================================
    // US-011 — HR & R18 On-Behalf Separation Intake (All 10 Separation Types)
    // =========================================================================

    public Map<String, Object> createHrSeparationCase(final Hrm07SecurityContext ctx, final Map<String, Object> body, final String idempotencyKey) {
        if (!ctx.isHrManager() && !ctx.isHrOfficer() && !ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                    "Only HR Officer (R18), HR Manager (R17), or Principal (R05) holding hrm07.case.intake may initiate cases.");
        }
        final String sepType = requireNonBlank(JsonUtil.str(body, "separationType"), "separationType").toUpperCase(Locale.ROOT);
        if (!ExitStateMachine.ALL_SEPARATION_TYPES.contains(sepType)) {
            throw new ProblemJson.ApiException(400, "HRM07_INVALID_SEPARATION_TYPE", "Bad Request",
                    "Unsupported separationType: " + sepType);
        }
        if (ctx.isHrOfficer() && !"RESIGNATION".equals(sepType)) {
            throw new ProblemJson.ApiException(403, "HRM07_R18_RESIGNATION_ONLY", "Forbidden",
                    "HR Officer (R18) may only initiate on-behalf paper RESIGNATION cases.");
        }
        final UUID empId = parseRequiredUuid(JsonUtil.str(body, "employeeId"), "employeeId");
        final UUID empUserId = parseOptionalUuid(JsonUtil.str(body, "employeeUserId"));
        if ((empUserId != null && empUserId.equals(ctx.getUserId()))
                || (ctx.getEmployeeId() != null && ctx.getEmployeeId().equals(empId))) {
            throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                    "SoD violation: actor cannot initiate an HR separation case for themselves.");
        }

        final UUID collegeId = parseRequiredUuid(JsonUtil.str(body, "collegeId"), "collegeId");
        final UUID deptId = parseOptionalUuid(JsonUtil.str(body, "departmentId"));
        final UUID resignationDocRef = parseOptionalUuid(JsonUtil.str(body, "resignationLetterDocRef"));
        final UUID dueProcessDocRef = parseOptionalUuid(JsonUtil.str(body, "dueProcessDocRef"));
        final LocalDate dueProcessDate = parseOptionalDate(JsonUtil.str(body, "dueProcessDocDate"));
        final String hrm03AbsenceRef = JsonUtil.str(body, "hrm03AbsenceRef"); // optional on ABSCONDING
        final String nomineeEmail = JsonUtil.str(body, "nomineeEmail");
        final String nomineeName = JsonUtil.str(body, "nomineeName");
        final String rehireEligible = JsonUtil.strOr(body, "rehireEligible",
                ("TERMINATION".equals(sepType) || "ABSCONDING".equals(sepType)) ? "NO" : "YES").toUpperCase(Locale.ROOT);
        final boolean saveAsDraft = Boolean.TRUE.equals(JsonUtil.bool(body, "saveAsDraft"));

        if (ctx.isHrOfficer() && resignationDocRef == null) {
            throw new ProblemJson.ApiException(422, "HRM07_PAPER_SCAN_REQUIRED", "Unprocessable Entity",
                    "HR Officer (R18) on-behalf paper resignation requires mandatory STM-06 resignationLetterDocRef.");
        }
        if (!saveAsDraft && ("TERMINATION".equals(sepType) || "ABSCONDING".equals(sepType))
                && (dueProcessDocRef == null || dueProcessDate == null)) {
            throw new ProblemJson.ApiException(422, "HRM07_DUE_PROCESS_REQUIRED", "Unprocessable Entity",
                    sepType + " requires STM-06 dueProcessDocRef and dueProcessDocDate.");
        }
        if ("DEATH_IN_SERVICE".equals(sepType) && !saveAsDraft && (nomineeEmail == null || nomineeEmail.isEmpty())) {
            throw new ProblemJson.ApiException(422, "HRM07_NOMINEE_EMAIL_REQUIRED", "Unprocessable Entity",
                    "DEATH_IN_SERVICE requires HR-verified nomineeEmail.");
        }

        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                if (idempotencyKey != null && !idempotencyKey.isEmpty()) {
                    Map<String, Object> existing = findCaseByIdempotencyKey(conn, ctx.getTenantId(), idempotencyKey);
                    if (existing != null) return existing;
                }
                Map<String, Object> policy = loadActivePolicy(conn, ctx.getTenantId());
                if (policy == null) {
                    throw new ProblemJson.ApiException(422, "HRM07_POLICY_MISSING", "Unprocessable Entity",
                            "Active tenant exit policy is required.");
                }
                String staffCat = JsonUtil.strOr(body, "staffCategory", "NON_TEACHING").toUpperCase(Locale.ROOT);
                @SuppressWarnings("unchecked")
                Map<String, Object> cadreMap = (Map<String, Object>) policy.get("cadreNoticeDays");
                int noticeDays = NoticeEngine.resolveCadreNoticeDays(cadreMap, staffCat);
                String clockMode = String.valueOf(policy.get("noticeClockStartMode"));
                boolean leaveExtends = Boolean.TRUE.equals(policy.get("leaveExtendsLwd"));

                LocalDate todayIst = NoticeEngine.todayIst();
                LocalDate proposedLwd = parseOptionalDate(JsonUtil.str(body, "proposedLwd"));
                NoticeEngine.NoticeComputation comp = NoticeEngine.compute(
                        sepType, noticeDays, clockMode, todayIst, null, proposedLwd, leaveExtends, 0, 0
                );

                String initialStatus;
                if (saveAsDraft) {
                    initialStatus = ExitStateMachine.DRAFT;
                } else if ("RESIGNATION".equals(sepType)) {
                    initialStatus = ExitStateMachine.SUBMITTED;
                } else if ("DEATH_IN_SERVICE".equals(sepType)) {
                    initialStatus = ExitStateMachine.SUBMITTED;
                } else {
                    // HR-initiated statutory/involuntary cases route directly to PENDING_PRINCIPAL_APPROVAL
                    initialStatus = ExitStateMachine.PENDING_PRINCIPAL_APPROVAL;
                }

                String channel = ctx.isHrOfficer() ? "HR_ON_BEHALF_PAPER"
                        : (ctx.isPrincipal() ? "PRINCIPAL_INITIATED" : "HR_INITIATED");
                UUID caseId = UUID.randomUUID();
                String caseNumber = "EXT-" + todayIst.getYear() + "-" + caseId.toString().substring(0, 8).toUpperCase(Locale.ROOT);
                LocalDate doj = parseOptionalDate(JsonUtil.str(body, "dateOfJoining"));

                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO hrm.exit_cases (id, tenant_id, case_number, employee_id, employee_user_id, employee_no, " +
                        "college_id, department_id, staff_category, date_of_joining, separation_type, initiation_channel, " +
                        "initiator_user_id, initiator_role, status, rehire_eligible, reason_code, reason_summary, " +
                        "resignation_letter_doc_ref, due_process_doc_ref, due_process_doc_date, hrm03_absence_ref, " +
                        "personal_contact_email, nominee_name, nominee_email, nominee_verified_by, " +
                        "policy_id, policy_notice_days, submitted_date_ist, proposed_lwd, standard_lwd, buyout_recovery_days, " +
                        "idempotency_key, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    ins.setObject(1, caseId);
                    ins.setObject(2, ctx.getTenantId());
                    ins.setString(3, caseNumber);
                    ins.setObject(4, empId);
                    ins.setObject(5, empUserId);
                    ins.setString(6, JsonUtil.str(body, "employeeNo"));
                    ins.setObject(7, collegeId);
                    ins.setObject(8, deptId);
                    ins.setString(9, staffCat);
                    ins.setDate(10, doj == null ? null : Date.valueOf(doj));
                    ins.setString(11, sepType);
                    ins.setString(12, channel);
                    ins.setObject(13, ctx.getUserId());
                    ins.setString(14, ctx.getRoleCode());
                    ins.setString(15, initialStatus);
                    ins.setString(16, rehireEligible);
                    ins.setString(17, JsonUtil.str(body, "reasonCode"));
                    ins.setString(18, JsonUtil.str(body, "reasonSummary"));
                    ins.setObject(19, resignationDocRef);
                    ins.setObject(20, dueProcessDocRef);
                    ins.setDate(21, dueProcessDate == null ? null : Date.valueOf(dueProcessDate));
                    ins.setString(22, hrm03AbsenceRef);
                    ins.setString(23, JsonUtil.str(body, "personalContactEmail"));
                    ins.setString(24, nomineeName);
                    ins.setString(25, nomineeEmail);
                    ins.setObject(26, "DEATH_IN_SERVICE".equals(sepType) ? ctx.getUserId() : null);
                    ins.setObject(27, UUID.fromString(String.valueOf(policy.get("id"))));
                    ins.setInt(28, comp.policyNoticeDays);
                    ins.setDate(29, Date.valueOf(todayIst));
                    ins.setDate(30, Date.valueOf(comp.effectiveLwd));
                    ins.setDate(31, Date.valueOf(comp.standardLwd));
                    ins.setInt(32, comp.buyoutRecoveryDays);
                    ins.setString(33, idempotencyKey);
                    ins.setObject(34, ctx.getUserId());
                    ins.executeUpdate();
                } catch (SQLException ex) {
                    if ("23505".equals(ex.getSQLState())) {
                        throw new ProblemJson.ApiException(409, "ACTIVE_EXIT_EXISTS", "Conflict",
                                "An active exit case already exists for this employee.");
                    }
                    throw ex;
                }

                writeStageHistory(conn, ctx, caseId, null, initialStatus, "CASE_INTAKE_" + sepType,
                        "Initiated via " + channel);
                writeAudit(conn, ctx, "HRM07_CASE_CREATED", "EXIT_CASE", caseId, "SUCCESS",
                        "{\"caseNumber\":\"" + caseNumber + "\",\"separationType\":\"" + sepType + "\",\"status\":\"" + initialStatus + "\"}");
                return loadCaseById(conn, ctx, caseId);
            }
        });
    }

    // =========================================================================
    // US-013 — Case Read, DRAFT->SUBMITTED, DRAFT/SUBMITTED->CANCELLED & History
    // =========================================================================

    public Map<String, Object> listCases(final Hrm07SecurityContext ctx) {
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                if (ctx.isCollegeAdmin()) {
                    throw new ProblemJson.ApiException(403, "HRM07_R04_E1_ONLY", "Forbidden",
                            "College Admin (R04) cannot access E2 separation cases; use /campus-offboarding.");
                }
                if (ctx.isDelegateEligibleRole() && !hasActiveDelegation(conn, ctx, null)) {
                    throw new ProblemJson.ApiException(403, "HRM07_DELEGATION_REQUIRED", "Forbidden",
                            "Role " + ctx.getRoleCode() + " requires an active Principal (R05) delegation to read separation cases.");
                }
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT * FROM hrm.exit_cases WHERE tenant_id = ? ORDER BY created_at DESC LIMIT 200")) {
                    ps.setObject(1, ctx.getTenantId());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) items.add(mapCaseRow(rs, ctx));
                    }
                }
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("items", items);
                out.put("total", Integer.valueOf(items.size()));
                return out;
            }
        });
    }

    public Map<String, Object> getCase(final Hrm07SecurityContext ctx, final UUID caseId) {
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                if (ctx.isCollegeAdmin()) {
                    Map<String, Object> own = loadCaseByIdNullable(conn, ctx, caseId);
                    if (own == null || !ctx.getUserId().toString().equals(own.get("employeeUserId"))) {
                        throw new ProblemJson.ApiException(403, "HRM07_R04_E1_ONLY", "Forbidden",
                                "College Admin (R04) cannot access E2 separation cases.");
                    }
                    return own;
                }
                if (ctx.isDelegateEligibleRole() && !hasActiveDelegation(conn, ctx, caseId)) {
                    Map<String, Object> own = loadCaseByIdNullable(conn, ctx, caseId);
                    if (own == null || !ctx.getUserId().toString().equals(own.get("employeeUserId"))) {
                        throw new ProblemJson.ApiException(403, "HRM07_DELEGATION_REQUIRED", "Forbidden",
                                "Role " + ctx.getRoleCode() + " requires an active Principal (R05) delegation for this case.");
                    }
                    return own;
                }
                return loadCaseById(conn, ctx, caseId);
            }
        });
    }

    public Map<String, Object> submitDraftCase(final Hrm07SecurityContext ctx, final UUID caseId) {
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> existing = loadCaseById(conn, ctx, caseId);
                String current = String.valueOf(existing.get("status"));
                String sepType = String.valueOf(existing.get("separationType"));
                String target = "RESIGNATION".equals(sepType)
                        ? (ctx.isHod() ? ExitStateMachine.PENDING_PRINCIPAL_APPROVAL : ExitStateMachine.SUBMITTED)
                        : ("DEATH_IN_SERVICE".equals(sepType) ? ExitStateMachine.SUBMITTED : ExitStateMachine.PENDING_PRINCIPAL_APPROVAL);
                ExitStateMachine.requireTransition(current, ExitStateMachine.SUBMITTED);
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET status = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'")) {
                    upd.setString(1, target);
                    upd.setObject(2, ctx.getUserId());
                    upd.setObject(3, ctx.getTenantId());
                    upd.setObject(4, caseId);
                    if (upd.executeUpdate() == 0) {
                        throw new ProblemJson.ApiException(409, "HRM07_VERSION_CONFLICT", "Conflict", "Case is no longer in DRAFT.");
                    }
                }
                writeStageHistory(conn, ctx, caseId, current, target, "CASE_SUBMITTED", "Draft submitted");
                writeAudit(conn, ctx, "HRM07_CASE_SUBMITTED", "EXIT_CASE", caseId, "SUCCESS", "{\"toStatus\":\"" + target + "\"}");
                return loadCaseById(conn, ctx, caseId);
            }
        });
    }

    public Map<String, Object> cancelPreApprovalCase(final Hrm07SecurityContext ctx, final UUID caseId, final Map<String, Object> body) {
        final String reason = requireNonBlank(JsonUtil.str(body, "reason"), "reason");
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                Map<String, Object> existing = loadCaseById(conn, ctx, caseId);
                String current = String.valueOf(existing.get("status"));
                ExitStateMachine.requireTransition(current, ExitStateMachine.CANCELLED);
                boolean isOwn = ctx.getUserId().toString().equals(existing.get("employeeUserId"));
                if (!isOwn && !ctx.isHrManager() && !ctx.isPrincipal()) {
                    throw new ProblemJson.ApiException(403, "HRM07_FORBIDDEN", "Forbidden",
                            "Only the employee (own unapproved case), HR Manager (R17), or Principal (R05) may cancel prior to approval.");
                }
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE hrm.exit_cases SET status = 'CANCELLED', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ? AND status IN ('DRAFT','SUBMITTED')")) {
                    upd.setObject(1, ctx.getUserId());
                    upd.setObject(2, ctx.getTenantId());
                    upd.setObject(3, caseId);
                    if (upd.executeUpdate() == 0) {
                        throw new ProblemJson.ApiException(422, "HRM07_CANNOT_CANCEL", "Unprocessable Entity",
                                "Case cannot be cancelled in its current state.");
                    }
                }
                writeStageHistory(conn, ctx, caseId, current, ExitStateMachine.CANCELLED, "CASE_CANCELLED",
                        Hrm07SecurityMasker.maskSensitive(reason));
                writeAudit(conn, ctx, "HRM07_CASE_CANCELLED", "EXIT_CASE", caseId, "SUCCESS",
                        "{\"fromStatus\":\"" + current + "\"}");
                return loadCaseById(conn, ctx, caseId);
            }
        });
    }

    public Map<String, Object> getCaseHistory(final Hrm07SecurityContext ctx, final UUID caseId) {
        return executeTenant(ctx, new Hrm07Database.SqlWork<Map<String, Object>>() {
            @Override
            public Map<String, Object> apply(Connection conn) throws SQLException {
                List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, from_status, to_status, actor_id, actor_role, action_code, reason_redacted, correlation_id, changed_at " +
                        "FROM hrm.exit_stage_history WHERE tenant_id = ? AND exit_case_id = ? ORDER BY changed_at ASC")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, caseId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("id", rs.getObject("id").toString());
                            row.put("fromStatus", rs.getString("from_status"));
                            row.put("toStatus", rs.getString("to_status"));
                            row.put("actorId", rs.getObject("actor_id").toString());
                            row.put("actorRole", rs.getString("actor_role"));
                            row.put("actionCode", rs.getString("action_code"));
                            row.put("reasonRedacted", rs.getString("reason_redacted"));
                            row.put("correlationId", rs.getString("correlation_id"));
                            row.put("changedAt", rs.getTimestamp("changed_at").toInstant().toString());
                            items.add(row);
                        }
                    }
                }
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("caseId", caseId.toString());
                out.put("items", items);
                return out;
            }
        });
    }

    // =========================================================================
    // US-029 (G3 Public Route) — Strictly Tier E1 Letter Verification
    // =========================================================================

    public Map<String, Object> verifyLetterPublic(final String code) {
        if (code == null || code.trim().length() < 32) {
            Map<String, Object> invalid = new LinkedHashMap<String, Object>();
            invalid.put("valid", Boolean.FALSE);
            return invalid;
        }
        try {
            return db.withPublicVerifyTransaction(new Hrm07Database.SqlWork<Map<String, Object>>() {
                @Override
                public Map<String, Object> apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT valid, employee_no, join_date, approved_lwd, closed_at " +
                            "FROM hrm.hrm07_verify_letter_public(?)")) {
                        ps.setString(1, code.trim());
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) {
                                Map<String, Object> out = new LinkedHashMap<String, Object>();
                                out.put("valid", Boolean.valueOf(rs.getBoolean("valid")));
                                out.put("employeeNo", rs.getString("employee_no"));
                                Date jd = rs.getDate("join_date");
                                Date lwd = rs.getDate("approved_lwd");
                                Timestamp closed = rs.getTimestamp("closed_at");
                                out.put("joinDate", jd == null ? null : jd.toString());
                                out.put("approvedLwd", lwd == null ? null : lwd.toString());
                                out.put("closedAt", closed == null ? null : closed.toInstant().toString());
                                return out;
                            }
                        }
                    }
                    Map<String, Object> notFound = new LinkedHashMap<String, Object>();
                    notFound.put("valid", Boolean.FALSE);
                    return notFound;
                }
            });
        } catch (SQLException ex) {
            throw new ProblemJson.ApiException(503, "HRM07_DB_UNAVAILABLE", "Service Unavailable",
                    "Verification lookup failed.");
        }
    }

    // =========================================================================
    // Internal Helpers
    // =========================================================================

    protected <T> T executeTenant(Hrm07SecurityContext ctx, Hrm07Database.SqlWork<T> work) {
        try {
            return db.withTenantTransaction(ctx, work);
        } catch (ProblemJson.ApiException ex) {
            throw ex;
        } catch (SQLException ex) {
            if ("42501".equals(ex.getSQLState())) {
                throw new ProblemJson.ApiException(403, "HRM07_RLS_OR_APPEND_ONLY_DENIED", "Forbidden",
                        "Database security policy denied this operation.");
            }
            if ("23514".equals(ex.getSQLState())) {
                throw new ProblemJson.ApiException(422, "HRM07_CONSTRAINT_VIOLATION", "Unprocessable Entity",
                        "Domain constraint violation.");
            }
            throw new ProblemJson.ApiException(500, "HRM07_DB_ERROR", "Internal Server Error",
                    "Database operation failed.");
        }
    }

    protected boolean hasActiveDelegation(Connection conn, Hrm07SecurityContext ctx, UUID caseId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT hrm.hrm07_has_active_delegation(?, ?)")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, caseId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    protected Map<String, Object> loadActivePolicy(Connection conn, UUID tenantId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, version_no, effective_from, cadre_notice_days_json::text, notice_clock_start_mode, timezone_id, " +
                "leave_extends_lwd, withdrawal_cutoff_days, approver_sla_working_days, clearance_reminder_offsets_json::text, " +
                "revocation_hour_ist, revocation_unacked_alert_hours, fallback_grace_days_after_lwd, " +
                "allow_r17_death_in_service_confirm, working_day_calendar_mode, weekly_off_days_json::text, " +
                "is_unconfirmed_placeholder, placeholder_flags_json::text, status " +
                "FROM hrm.exit_policies WHERE tenant_id = ? AND status = 'ACTIVE' ORDER BY version_no DESC LIMIT 1")) {
            ps.setObject(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Map<String, Object> m = new LinkedHashMap<String, Object>();
                m.put("id", rs.getObject("id").toString());
                m.put("versionNo", Integer.valueOf(rs.getInt("version_no")));
                m.put("effectiveFrom", rs.getDate("effective_from").toString());
                m.put("cadreNoticeDays", JsonUtil.parseAny(rs.getString(4)));
                m.put("noticeClockStartMode", rs.getString("notice_clock_start_mode"));
                m.put("timezoneId", rs.getString("timezone_id"));
                m.put("leaveExtendsLwd", Boolean.valueOf(rs.getBoolean("leave_extends_lwd")));
                m.put("withdrawalCutoffDays", Integer.valueOf(rs.getInt("withdrawal_cutoff_days")));
                m.put("approverSlaWorkingDays", Integer.valueOf(rs.getInt("approver_sla_working_days")));
                m.put("clearanceReminderOffsets", JsonUtil.parseAny(rs.getString(10)));
                m.put("revocationHourIst", Integer.valueOf(rs.getInt("revocation_hour_ist")));
                m.put("revocationUnackedAlertHours", Integer.valueOf(rs.getInt("revocation_unacked_alert_hours")));
                m.put("fallbackGraceDaysAfterLwd", Integer.valueOf(rs.getInt("fallback_grace_days_after_lwd")));
                m.put("allowR17DeathInServiceConfirm", Boolean.valueOf(rs.getBoolean("allow_r17_death_in_service_confirm")));
                m.put("workingDayCalendarMode", rs.getString("working_day_calendar_mode"));
                m.put("weeklyOffDays", JsonUtil.parseAny(rs.getString(16)));
                m.put("isUnconfirmedPlaceholder", Boolean.valueOf(rs.getBoolean("is_unconfirmed_placeholder")));
                m.put("placeholderFlags", JsonUtil.parseAny(rs.getString(18)));
                m.put("status", rs.getString("status"));
                return m;
            }
        }
    }

    protected Map<String, Object> findCaseByIdempotencyKey(Connection conn, UUID tenantId, String key) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM hrm.exit_cases WHERE tenant_id = ? AND idempotency_key = ? LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setString(2, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapCaseRow(rs, null);
                return null;
            }
        }
    }

    protected Map<String, Object> loadCaseById(Connection conn, Hrm07SecurityContext ctx, UUID caseId) throws SQLException {
        Map<String, Object> m = loadCaseByIdNullable(conn, ctx, caseId);
        if (m == null) {
            throw new ProblemJson.ApiException(404, "HRM07_CASE_NOT_FOUND", "Not Found", "Exit case not found.");
        }
        return m;
    }

    protected Map<String, Object> loadCaseByIdNullable(Connection conn, Hrm07SecurityContext ctx, UUID caseId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM hrm.exit_cases WHERE tenant_id = ? AND id = ? LIMIT 1")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, caseId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return mapCaseRow(rs, ctx);
            }
        }
    }

    protected Map<String, Object> mapCaseRow(ResultSet rs, Hrm07SecurityContext ctx) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("id", rs.getObject("id").toString());
        m.put("caseNumber", rs.getString("case_number"));
        m.put("employeeId", rs.getObject("employee_id").toString());
        Object empUser = rs.getObject("employee_user_id");
        m.put("employeeUserId", empUser == null ? null : empUser.toString());
        m.put("employeeNo", rs.getString("employee_no"));
        m.put("collegeId", rs.getObject("college_id").toString());
        Object dept = rs.getObject("department_id");
        m.put("departmentId", dept == null ? null : dept.toString());
        m.put("staffCategory", rs.getString("staff_category"));
        m.put("separationType", rs.getString("separation_type"));
        m.put("initiationChannel", rs.getString("initiation_channel"));
        m.put("status", rs.getString("status"));
        m.put("priorActiveState", rs.getString("prior_active_state"));
        m.put("policyNoticeDays", Integer.valueOf(rs.getInt("policy_notice_days")));
        Date prop = rs.getDate("proposed_lwd");
        Date std = rs.getDate("standard_lwd");
        Date appr = rs.getDate("approved_lwd");
        m.put("proposedLwd", prop == null ? null : prop.toString());
        m.put("standardLwd", std == null ? null : std.toString());
        m.put("approvedLwd", appr == null ? null : appr.toString());
        m.put("waivedDays", Integer.valueOf(rs.getInt("waived_days")));
        m.put("buyoutRecoveryDays", Integer.valueOf(rs.getInt("buyout_recovery_days")));
        m.put("interviewSchedulingStatus", rs.getString("interview_scheduling_status"));
        m.put("personalEmailOtpVerified", Boolean.valueOf(rs.getBoolean("personal_email_otp_verified")));
        m.put("rowVersion", Integer.valueOf(rs.getInt("row_version")));

        boolean canSeeSensitiveE2 = ctx == null || ctx.isHrManager() || ctx.isPrincipal()
                || (empUser != null && empUser.equals(ctx.getUserId()));
        if (canSeeSensitiveE2) {
            m.put("rehireEligible", rs.getString("rehire_eligible"));
            m.put("reasonCode", rs.getString("reason_code"));
            m.put("personalContactEmailMasked", Hrm07SecurityMasker.maskEmail(rs.getString("personal_contact_email")));
        }
        return m;
    }

    protected void writeStageHistory(Connection conn, Hrm07SecurityContext ctx, UUID caseId,
                                     String fromStatus, String toStatus, String actionCode, String reason) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.exit_stage_history (tenant_id, exit_case_id, from_status, to_status, actor_id, actor_role, action_code, reason_redacted, correlation_id, created_by) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, caseId);
            ps.setString(3, fromStatus);
            ps.setString(4, toStatus);
            ps.setObject(5, ctx.getUserId());
            ps.setString(6, ctx.getRoleCode());
            ps.setString(7, actionCode);
            ps.setString(8, Hrm07SecurityMasker.maskSensitive(reason));
            ps.setString(9, ctx.getCorrelationId());
            ps.setObject(10, ctx.getUserId());
            ps.executeUpdate();
        }
    }

    protected void insertOutbox(Connection conn, UUID tenantId, String aggregateType, UUID aggregateId,
                                String eventType, Map<String, Object> payload) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO sys.outbox_events (tenant_id, service, aggregate_type, aggregate_id, event_type, payload, status, attempts) " +
                "VALUES (?, 'HRM-07', ?, ?, ?, ?::jsonb, 'PENDING', 0)")) {
            ps.setObject(1, tenantId);
            ps.setString(2, aggregateType);
            ps.setObject(3, aggregateId);
            ps.setString(4, eventType);
            ps.setString(5, JsonUtil.toJson(payload));
            ps.executeUpdate();
        }
    }

    protected void writeAudit(Connection conn, Hrm07SecurityContext ctx, String action, String resourceType,
                              UUID resourceId, String status, String detailJson) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO audit.events (tenant_id, college_id, event_time, action, principal_id, principal_type, " +
                "resource_type, resource_id, status, severity, correlation_id, detail, created_by) " +
                "VALUES (?, ?, now(), ?, ?, ?, ?, ?, ?, 'INFO', ?, ?::jsonb, ?)")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, ctx.getCollegeId());
            ps.setString(3, action);
            ps.setObject(4, ctx.getUserId());
            ps.setString(5, ctx.getRoleCode());
            ps.setString(6, resourceType);
            ps.setObject(7, resourceId);
            ps.setString(8, status);
            ps.setString(9, ctx.getCorrelationId());
            ps.setString(10, Hrm07SecurityMasker.maskSensitive(detailJson == null ? "{}" : detailJson));
            ps.setObject(11, ctx.getUserId());
            ps.executeUpdate();
        }
    }

    private void requireCanReadPolicy(Hrm07SecurityContext ctx) {
        if (ctx.isPublicVerifyLetter()) {
            throw new ProblemJson.ApiException(401, "HRM07_UNAUTHORIZED", "Unauthorized", "Authentication required.");
        }
    }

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

    private static int positiveOrDefault(Integer v, int def) {
        return (v == null || v.intValue() < 0) ? def : v.intValue();
    }
}
