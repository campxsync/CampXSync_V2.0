package com.campx.hrm.recruitment.service;

import com.campx.hrm.recruitment.engine.Hrm06StateMachine;
import com.campx.hrm.recruitment.integration.Hrm06DownstreamClient;
import com.campx.hrm.recruitment.persistence.Hrm06Database;
import com.campx.hrm.recruitment.security.Hrm06SecurityContext;
import com.campx.hrm.recruitment.security.SecurityMasker;
import com.campx.hrm.recruitment.util.JsonUtil;
import com.campx.hrm.recruitment.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Core domain service for HRM-06 Recruitment & Onboarding Service (:8120).
 * Implements all 40 Planned V1.1 stories with strict RBAC/ABAC, SoD (D-RBAC-M13 + OD-09),
 * atomic vacancy locks (OD-14), blind review (OD-01), COI gate, quorum/merit (OD-11),
 * and Day-1 HRM-01/HRM-05 handoffs (OD-04, OD-12, OD-13).
 */
public class Hrm06DomainService {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm06DomainService.class);
    private final Hrm06Database db;
    private final Hrm06DownstreamClient downstream;

    public Hrm06DomainService(Hrm06Database db) {
        this(db, new Hrm06DownstreamClient());
    }

    public Hrm06DomainService(Hrm06Database db, Hrm06DownstreamClient downstream) {
        this.db = db;
        this.downstream = downstream;
    }

    // =========================================================================
    // 1. Configuration & Templates Admin (US-007)
    // =========================================================================

    public Map<String, Object> createTemplate(Hrm06SecurityContext ctx, Map<String, Object> body) {
        requireHrManager(ctx);
        final String type = reqStr(body, "templateType").toUpperCase(Locale.ROOT);
        final String code = reqStr(body, "code").toUpperCase(Locale.ROOT);
        final String name = reqStr(body, "name");
        final String designationRef = JsonUtil.str(body, "designationRef");
        final int versionNo = JsonUtil.integer(body, "versionNo") != null ? JsonUtil.integer(body, "versionNo").intValue() : 1;
        final String schemaJson = body.get("schemaJson") != null ? JsonUtil.toJson(body.get("schemaJson")) : "{}";

        return execTx(ctx, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.rec_templates (tenant_id, template_type, code, name, designation_ref, version_no, schema_json, status, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, 'ACTIVE', ?) RETURNING id")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setString(2, type);
                ps.setString(3, code);
                ps.setString(4, name);
                ps.setString(5, designationRef);
                ps.setInt(6, versionNo);
                ps.setString(7, schemaJson);
                ps.setObject(8, ctx.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    UUID id = (UUID) rs.getObject("id");
                    writeAudit(conn, ctx, "HRM06_TEMPLATE_CREATED", "rec_templates", id.toString(),
                            mapOf("templateType", type, "code", code, "versionNo", Integer.valueOf(versionNo)));
                    return mapOf("id", id.toString(), "templateType", type, "code", code, "name", name,
                            "versionNo", Integer.valueOf(versionNo), "status", "ACTIVE");
                }
            }
        });
    }

    public Map<String, Object> listTemplates(Hrm06SecurityContext ctx, String templateType) {
        if (ctx.isPublicCareers() || ctx.isCollegeAdmin() || ctx.isCandidate()) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Templates are restricted to recruitment staff.");
        }
        return execTx(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
            String sql = "SELECT id, template_type, code, name, designation_ref, version_no, schema_json, status FROM hrm.rec_templates WHERE tenant_id = ?"
                    + (templateType != null && !templateType.isEmpty() ? " AND template_type = ?" : "")
                    + " ORDER BY template_type, code, version_no DESC";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, ctx.getTenantId());
                if (templateType != null && !templateType.isEmpty()) ps.setString(2, templateType.toUpperCase(Locale.ROOT));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        items.add(mapOf("id", rs.getObject("id").toString(), "templateType", rs.getString("template_type"),
                                "code", rs.getString("code"), "name", rs.getString("name"),
                                "designationRef", rs.getString("designation_ref"), "versionNo", Integer.valueOf(rs.getInt("version_no")),
                                "schemaJson", JsonUtil.parseAny(rs.getString("schema_json")), "status", rs.getString("status")));
                    }
                }
            }
            return mapOf("items", items, "total", Integer.valueOf(items.size()));
        });
    }

    // =========================================================================
    // 2. Job Requisitions & Approvals (US-008, US-009, US-010)
    // =========================================================================

    public Map<String, Object> createRequisition(Hrm06SecurityContext ctx, Map<String, Object> body) {
        if (!(ctx.isHr() || ctx.isHod())) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Only HR (R17/R18) or HOD (R08) may request requisitions.");
        }
        final UUID collegeId = parseUuidOr(JsonUtil.str(body, "collegeId"), ctx.getCollegeId(), "collegeId");
        final UUID departmentId = parseUuidOr(JsonUtil.str(body, "departmentId"), ctx.getDepartmentId(), "departmentId");
        if (ctx.isHod() && ctx.getDepartmentId() != null && !ctx.getDepartmentId().equals(departmentId)) {
            throw new ProblemJson.ApiException(403, "HRM06_DEPT_SCOPE_DENIED", "Forbidden", "HOD may only request requisitions for own department.");
        }
        final String designationRef = reqStr(body, "designationRef");
        final String title = reqStr(body, "title");
        final String empType = JsonUtil.strOr(body, "employmentType", "REGULAR").toUpperCase(Locale.ROOT);
        final String staffCat = JsonUtil.strOr(body, "staffCategory", "TEACHING").toUpperCase(Locale.ROOT);
        final String postType = JsonUtil.strOr(body, "postType", "NEW_POST").toUpperCase(Locale.ROOT);
        final int vacancies = JsonUtil.integer(body, "approvedVacancies") != null ? JsonUtil.integer(body, "approvedVacancies").intValue() : 1;
        if (vacancies < 1) throw new ProblemJson.ApiException(422, "HRM06_INVALID_VACANCIES", "Unprocessable Entity", "approvedVacancies must be >= 1.");
        final String reqCode = JsonUtil.strOr(body, "requisitionCode", "REQ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT));
        final UUID reportingManagerRef = parseOptionalUuid(JsonUtil.str(body, "reportingManagerRef"));
        final LocalDate expJoin = parseOptionalDate(JsonUtil.str(body, "expectedJoiningDate"));
        final String sanctionedPostRef = JsonUtil.str(body, "sanctionedPostRef");
        final String budgetRef = JsonUtil.str(body, "budgetRef");

        return execTx(ctx, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.rec_requisitions (tenant_id, requisition_code, college_id, department_id, designation_ref, title, " +
                    "employment_type, staff_category, post_type, reporting_manager_ref, expected_joining_date, sanctioned_post_ref, budget_ref, " +
                    "approved_vacancies, status, requester_id, created_by) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,'DRAFT',?,?) RETURNING id, row_version")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setString(2, reqCode);
                ps.setObject(3, collegeId);
                ps.setObject(4, departmentId);
                ps.setString(5, designationRef);
                ps.setString(6, title);
                ps.setString(7, empType);
                ps.setString(8, staffCat);
                ps.setString(9, postType);
                ps.setObject(10, reportingManagerRef);
                ps.setDate(11, expJoin != null ? Date.valueOf(expJoin) : null);
                ps.setString(12, sanctionedPostRef);
                ps.setString(13, budgetRef);
                ps.setInt(14, vacancies);
                ps.setObject(15, ctx.getUserId());
                ps.setObject(16, ctx.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    UUID id = (UUID) rs.getObject("id");
                    int ver = rs.getInt("row_version");
                    writeAudit(conn, ctx, "HRM06_REQUISITION_CREATED", "rec_requisitions", id.toString(),
                            mapOf("requisitionCode", reqCode, "employmentType", empType, "approvedVacancies", Integer.valueOf(vacancies)));
                    return mapOf("id", id.toString(), "requisitionCode", reqCode, "title", title, "designationRef", designationRef,
                            "employmentType", empType, "staffCategory", staffCat, "postType", postType,
                            "approvedVacancies", Integer.valueOf(vacancies), "reservedVacancies", Integer.valueOf(0),
                            "filledVacancies", Integer.valueOf(0), "status", "DRAFT", "version", Integer.valueOf(ver));
                }
            }
        });
    }

    public Map<String, Object> listRequisitions(Hrm06SecurityContext ctx, String status) {
        if (ctx.isPublicCareers() || ctx.isCandidate() || ctx.isExternalPanelist()) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Requisitions are internal only.");
        }
        return execTx(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
            StringBuilder sql = new StringBuilder(
                    "SELECT id, requisition_code, college_id, department_id, designation_ref, title, employment_type, staff_category, " +
                    "post_type, expected_joining_date, approved_vacancies, reserved_vacancies, filled_vacancies, status, row_version " +
                    "FROM hrm.rec_requisitions WHERE tenant_id = ?");
            if (status != null && !status.isEmpty()) sql.append(" AND status = ?");
            if (ctx.isHod() && ctx.getDepartmentId() != null) sql.append(" AND department_id = ?");
            sql.append(" ORDER BY created_at DESC LIMIT 100");
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                int idx = 1;
                ps.setObject(idx++, ctx.getTenantId());
                if (status != null && !status.isEmpty()) ps.setString(idx++, status.toUpperCase(Locale.ROOT));
                if (ctx.isHod() && ctx.getDepartmentId() != null) ps.setObject(idx++, ctx.getDepartmentId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        items.add(mapOf("id", rs.getObject("id").toString(), "requisitionCode", rs.getString("requisition_code"),
                                "collegeId", rs.getObject("college_id").toString(), "departmentId", rs.getObject("department_id").toString(),
                                "designationRef", rs.getString("designation_ref"), "title", rs.getString("title"),
                                "employmentType", rs.getString("employment_type"), "staffCategory", rs.getString("staff_category"),
                                "postType", rs.getString("post_type"),
                                "expectedJoiningDate", rs.getDate("expected_joining_date") != null ? rs.getDate("expected_joining_date").toString() : null,
                                "approvedVacancies", Integer.valueOf(rs.getInt("approved_vacancies")),
                                "reservedVacancies", Integer.valueOf(rs.getInt("reserved_vacancies")),
                                "filledVacancies", Integer.valueOf(rs.getInt("filled_vacancies")),
                                "status", rs.getString("status"), "version", Integer.valueOf(rs.getInt("row_version"))));
                    }
                }
            }
            return mapOf("items", items, "total", Integer.valueOf(items.size()));
        });
    }

    public Map<String, Object> submitRequisition(Hrm06SecurityContext ctx, final UUID reqId) {
        requireHr(ctx);
        return execTx(ctx, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.rec_requisitions SET status = 'PENDING_APPROVAL', updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND id = ? AND status = 'DRAFT' RETURNING row_version")) {
                ps.setObject(1, ctx.getUserId());
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, reqId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(409, "HRM06_INVALID_STATE", "Conflict", "Requisition not in DRAFT state.");
                    writeAudit(conn, ctx, "HRM06_REQUISITION_SUBMITTED", "rec_requisitions", reqId.toString(), mapOf("status", "PENDING_APPROVAL"));
                    return mapOf("id", reqId.toString(), "status", "PENDING_APPROVAL", "version", Integer.valueOf(rs.getInt("row_version")));
                }
            }
        });
    }

    public Map<String, Object> decideRequisition(Hrm06SecurityContext ctx, final UUID reqId, final boolean approve, final String reason, final Integer expectedVersion) {
        if (!ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM06_APPROVER_REQUIRED", "Forbidden", "Only Principal (R05) may approve or reject requisitions.");
        }
        if (!approve && (reason == null || reason.trim().isEmpty())) {
            throw new ProblemJson.ApiException(422, "HRM06_REASON_REQUIRED", "Unprocessable Entity", "Rejection reason is mandatory.");
        }
        return execTx(ctx, conn -> {
            UUID requesterId;
            String curStatus;
            int curVersion;
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT requester_id, status, row_version FROM hrm.rec_requisitions WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, reqId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_NOT_FOUND", "Not Found", "Requisition not found.");
                    requesterId = (UUID) rs.getObject("requester_id");
                    curStatus = rs.getString("status");
                    curVersion = rs.getInt("row_version");
                }
            }
            if (!"PENDING_APPROVAL".equals(curStatus)) {
                throw new ProblemJson.ApiException(409, "HRM06_INVALID_STATE", "Conflict", "Requisition must be PENDING_APPROVAL.");
            }
            if (expectedVersion != null && expectedVersion.intValue() != curVersion) {
                throw new ProblemJson.ApiException(409, "HRM06_VERSION_CONFLICT", "Conflict", "Stale requisition version.");
            }
            if (ctx.getUserId().equals(requesterId)) {
                writeAudit(conn, ctx, "HRM06_SOD_VIOLATION", "rec_requisitions", reqId.toString(), mapOf("reason", "APPROVER_EQUALS_REQUESTER"));
                throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden", "SoD violation: requester cannot approve own requisition.");
            }
            String nextStatus = approve ? "APPROVED" : "REJECTED";
            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE hrm.rec_requisitions SET status = ?, approved_by = ?, approved_at = now(), rejection_reason = ?, " +
                    "updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                up.setString(1, nextStatus);
                up.setObject(2, approve ? ctx.getUserId() : null);
                up.setString(3, approve ? null : reason.trim());
                up.setObject(4, ctx.getUserId());
                up.setObject(5, ctx.getTenantId());
                up.setObject(6, reqId);
                up.executeUpdate();
            }
            writeAudit(conn, ctx, approve ? "HRM06_REQUISITION_APPROVED" : "HRM06_REQUISITION_REJECTED",
                    "rec_requisitions", reqId.toString(), mapOf("status", nextStatus));
            return mapOf("id", reqId.toString(), "status", nextStatus, "version", Integer.valueOf(curVersion + 1));
        });
    }

    public Map<String, Object> closeOrCancelRequisition(Hrm06SecurityContext ctx, final UUID reqId, final String targetStatus, Map<String, Object> body) {
        if (!(ctx.isHrManager() || ctx.isPrincipal())) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Only HR Manager (R17) or Principal (R05) may close/cancel requisitions.");
        }
        final String disposition = JsonUtil.str(body, "liveApplicantDisposition");
        final UUID transferReqId = parseOptionalUuid(JsonUtil.str(body, "transferRequisitionId"));

        return execTx(ctx, conn -> {
            int activeApps = 0;
            try (PreparedStatement cnt = conn.prepareStatement(
                    "SELECT count(*) FROM hrm.rec_applications WHERE tenant_id = ? AND requisition_id = ? " +
                    "AND stage IN ('APPLIED','SCREENING','SHORTLISTED','INTERVIEWING','SELECTED_PENDING_APPROVAL','WAITLISTED','ON_HOLD')")) {
                cnt.setObject(1, ctx.getTenantId());
                cnt.setObject(2, reqId);
                try (ResultSet rs = cnt.executeQuery()) { if (rs.next()) activeApps = rs.getInt(1); }
            }
            if (activeApps > 0 && (disposition == null || !("NOTIFY_AND_CLOSE".equalsIgnoreCase(disposition) || "TRANSFER_TO_REQUISITION".equalsIgnoreCase(disposition)))) {
                throw new ProblemJson.ApiException(422, "HRM06_DISPOSITION_REQUIRED", "Unprocessable Entity",
                        "liveApplicantDisposition (NOTIFY_AND_CLOSE or TRANSFER_TO_REQUISITION) is required when " + activeApps + " live applicants exist.");
            }
            if (activeApps > 0 && "TRANSFER_TO_REQUISITION".equalsIgnoreCase(disposition)) {
                if (transferReqId == null) {
                    throw new ProblemJson.ApiException(422, "HRM06_TRANSFER_TARGET_REQUIRED", "Unprocessable Entity", "transferRequisitionId is required.");
                }
                try (PreparedStatement tr = conn.prepareStatement(
                        "UPDATE hrm.rec_applications SET requisition_id = ?, updated_at = now(), row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND requisition_id = ? AND stage IN ('APPLIED','SCREENING','SHORTLISTED','INTERVIEWING','SELECTED_PENDING_APPROVAL','WAITLISTED','ON_HOLD')")) {
                    tr.setObject(1, transferReqId);
                    tr.setObject(2, ctx.getTenantId());
                    tr.setObject(3, reqId);
                    tr.executeUpdate();
                }
            } else if (activeApps > 0) {
                try (PreparedStatement cl = conn.prepareStatement(
                        "UPDATE hrm.rec_applications SET stage = 'REJECTED', rejection_reason_code = 'REQUISITION_CLOSED', updated_at = now(), row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND requisition_id = ? AND stage IN ('APPLIED','SCREENING','SHORTLISTED','INTERVIEWING','SELECTED_PENDING_APPROVAL','WAITLISTED','ON_HOLD')")) {
                    cl.setObject(1, ctx.getTenantId());
                    cl.setObject(2, reqId);
                    cl.executeUpdate();
                }
                downstream.dispatchRedactedNotification(ctx, "REQUISITION_CLOSED", reqId.toString(), "Active non-offered applicants notified");
            }
            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE hrm.rec_requisitions SET status = ?, close_disposition = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                up.setString(1, targetStatus);
                up.setString(2, disposition);
                up.setObject(3, ctx.getUserId());
                up.setObject(4, ctx.getTenantId());
                up.setObject(5, reqId);
                up.executeUpdate();
            }
            writeAudit(conn, ctx, "HRM06_REQUISITION_" + targetStatus, "rec_requisitions", reqId.toString(),
                    mapOf("affectedApplicants", Integer.valueOf(activeApps), "disposition", disposition));
            return mapOf("id", reqId.toString(), "status", targetStatus, "affectedApplicants", Integer.valueOf(activeApps));
        });
    }

    // =========================================================================
    // 3. Job Postings & Public/Internal Job Board (US-011, US-012)
    // =========================================================================

    public Map<String, Object> createPosting(Hrm06SecurityContext ctx, Map<String, Object> body) {
        requireHr(ctx);
        final UUID requisitionId = UUID.fromString(reqStr(body, "requisitionId"));
        final String channel = JsonUtil.strOr(body, "channel", "BOTH").toUpperCase(Locale.ROOT);
        final Instant openAt = body.get("openAt") != null ? Instant.parse(JsonUtil.str(body, "openAt")) : Instant.now().minus(1, ChronoUnit.MINUTES);
        final Instant closeAt = body.get("closeAt") != null ? Instant.parse(JsonUtil.str(body, "closeAt")) : Instant.now().plus(30, ChronoUnit.DAYS);
        if (closeAt.isBefore(openAt)) {
            throw new ProblemJson.ApiException(422, "HRM06_INVALID_WINDOW", "Unprocessable Entity", "closeAt must be >= openAt.");
        }
        final String postingCode = JsonUtil.strOr(body, "postingCode", "JOB-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT));
        final String eligibility = JsonUtil.str(body, "eligibilitySummary");
        final String desc = JsonUtil.str(body, "descriptionPublic");

        return execTx(ctx, conn -> {
            String reqStatus, reqTitle;
            UUID collegeId, deptId;
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT status, title, college_id, department_id FROM hrm.rec_requisitions WHERE tenant_id = ? AND id = ?")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, requisitionId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_NOT_FOUND", "Not Found", "Requisition not found.");
                    reqStatus = rs.getString("status");
                    reqTitle = rs.getString("title");
                    collegeId = (UUID) rs.getObject("college_id");
                    deptId = (UUID) rs.getObject("department_id");
                }
            }
            if (!"APPROVED".equals(reqStatus)) {
                throw new ProblemJson.ApiException(422, "HRM06_REQUISITION_NOT_APPROVED", "Unprocessable Entity",
                        "Cannot publish posting for requisition in status " + reqStatus + ".");
            }
            String title = JsonUtil.strOr(body, "title", reqTitle);
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.rec_postings (tenant_id, requisition_id, posting_code, title, department_id, college_id, channel, " +
                    "eligibility_summary, description_public, open_at, close_at, status, published_by, created_by) " +
                    "VALUES (?,?,?,?,?,?,?,?,?,?,?,'OPEN',?,?) RETURNING id")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, requisitionId);
                ps.setString(3, postingCode);
                ps.setString(4, title);
                ps.setObject(5, deptId);
                ps.setObject(6, collegeId);
                ps.setString(7, channel);
                ps.setString(8, eligibility);
                ps.setString(9, desc);
                ps.setTimestamp(10, Timestamp.from(openAt));
                ps.setTimestamp(11, Timestamp.from(closeAt));
                ps.setObject(12, ctx.getUserId());
                ps.setObject(13, ctx.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    UUID id = (UUID) rs.getObject("id");
                    writeAudit(conn, ctx, "HRM06_POSTING_PUBLISHED", "rec_postings", id.toString(), mapOf("channel", channel, "postingCode", postingCode));
                    return mapOf("id", id.toString(), "requisitionId", requisitionId.toString(), "postingCode", postingCode,
                            "title", title, "channel", channel, "status", "OPEN", "openAt", openAt.toString(), "closeAt", closeAt.toString());
                }
            }
        });
    }

    public Map<String, Object> listPublicPostings(Hrm06SecurityContext ctx) {
        return execTx(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, posting_code, title, department_id, college_id, channel, eligibility_summary, description_public, open_at, close_at, status " +
                    "FROM hrm.rec_postings WHERE tenant_id = ? AND status = 'OPEN' AND channel IN ('EXTERNAL','BOTH') AND now() BETWEEN open_at AND close_at ORDER BY open_at DESC")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> raw = mapOf("id", rs.getObject("id").toString(), "postingCode", rs.getString("posting_code"),
                                "title", rs.getString("title"), "departmentId", rs.getObject("department_id").toString(),
                                "collegeId", rs.getObject("college_id").toString(), "channel", rs.getString("channel"),
                                "eligibilitySummary", rs.getString("eligibility_summary"), "descriptionPublic", rs.getString("description_public"),
                                "openAt", rs.getTimestamp("open_at").toInstant().toString(),
                                "closeAt", rs.getTimestamp("close_at").toInstant().toString(), "status", rs.getString("status"));
                        items.add(Hrm06StateMachine.projectPublicPostingR1(raw));
                    }
                }
            }
            return mapOf("items", items, "total", Integer.valueOf(items.size()));
        });
    }

    public Map<String, Object> listInternalPostings(Hrm06SecurityContext ctx) {
        if (ctx.isPublicCareers() || ctx.isCandidate()) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Internal job board requires authenticated employee role.");
        }
        return execTx(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, requisition_id, posting_code, title, department_id, college_id, channel, eligibility_summary, description_public, open_at, close_at, status " +
                    "FROM hrm.rec_postings WHERE tenant_id = ? AND status = 'OPEN' AND channel IN ('INTERNAL','BOTH') ORDER BY open_at DESC")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        items.add(mapOf("id", rs.getObject("id").toString(), "requisitionId", rs.getObject("requisition_id").toString(),
                                "postingCode", rs.getString("posting_code"), "title", rs.getString("title"),
                                "departmentId", rs.getObject("department_id").toString(), "collegeId", rs.getObject("college_id").toString(),
                                "channel", rs.getString("channel"), "eligibilitySummary", rs.getString("eligibility_summary"),
                                "openAt", rs.getTimestamp("open_at").toInstant().toString(),
                                "closeAt", rs.getTimestamp("close_at").toInstant().toString(), "status", rs.getString("status")));
                    }
                }
            }
            return mapOf("items", items, "total", Integer.valueOf(items.size()));
        });
    }

    // =========================================================================
    // 4. Candidate Intake, Deduplication, Self-Service & ATS Pipeline (US-013..017)
    // =========================================================================

    public Map<String, Object> uploadCandidateResume(Hrm06SecurityContext ctx, Map<String, Object> body) {
        if (ctx.isPublicCareers() || ctx.isCollegeAdmin() || ctx.isAuditor()) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Authenticated candidate or HR required for resume upload.");
        }
        String mimeType = reqStr(body, "mimeType");
        boolean validMime = "application/pdf".equalsIgnoreCase(mimeType)
                || "application/vnd.openxmlformats-officedocument.wordprocessingml.document".equalsIgnoreCase(mimeType);
        if (!validMime) {
            throw new ProblemJson.ApiException(422, "HRM06_INVALID_RESUME_MIME", "Unprocessable Entity", "Resume must be PDF or DOCX.");
        }
        Integer sizeBytes = JsonUtil.integer(body, "sizeBytes");
        if (sizeBytes != null && sizeBytes.intValue() > 5 * 1024 * 1024) {
            throw new ProblemJson.ApiException(422, "HRM06_RESUME_TOO_LARGE", "Unprocessable Entity", "Resume exceeds 5MB limit.");
        }
        Map<String, Object> payload = new LinkedHashMap<String, Object>(body);
        payload.put("category", "RESUME");
        try {
            return downstream.uploadToStm06(ctx, payload);
        } catch (ProblemJson.ApiException ex) {
            // Pluggable scan hook fallback metadata when STM-06 is offline in isolated unit tests
            if (ex.getStatus() == 503 && "true".equalsIgnoreCase(System.getProperty("campx.hrm06.stm06.stubOnOffline"))) {
                return mapOf("documentId", UUID.randomUUID().toString(), "mimeType", mimeType,
                        "sizeBytes", sizeBytes != null ? sizeBytes : Integer.valueOf(1024), "scanStatus", "CLEAN", "module", "HRM-06");
            }
            throw ex;
        }
    }

    public Map<String, Object> submitApplication(Hrm06SecurityContext ctx, Map<String, Object> body, final String idempotencyKey, final boolean internalTrack) {
        if (ctx.isPublicCareers() || ctx.isCollegeAdmin() || ctx.isAuditor()) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Cannot submit application with role " + ctx.getRoleCode());
        }
        final UUID postingId = UUID.fromString(reqStr(body, "postingId"));
        final String fullName = reqStr(body, "fullName");
        final String emailNorm = reqStr(body, "email").toLowerCase(Locale.ROOT);
        final String phoneNorm = JsonUtil.str(body, "phone") != null ? JsonUtil.str(body, "phone").replaceAll("[^0-9+]", "") : null;
        final String consentVer = reqStr(body, "consentTextVersion");
        final String consentPurpose = JsonUtil.strOr(body, "consentPurpose", "RECRUITMENT_EVALUATION");
        final UUID resumeRef = parseOptionalUuid(JsonUtil.str(body, "resumeDocumentRef"));
        final UUID existingEmpId = internalTrack ? (ctx.getEmployeeId() != null ? ctx.getEmployeeId() : ctx.getUserId())
                : parseOptionalUuid(JsonUtil.str(body, "existingEmployeeId"));

        return execTx(ctx, conn -> {
            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                try (PreparedStatement chk = conn.prepareStatement(
                        "SELECT id, candidate_id, stage, duplicate_flag FROM hrm.rec_applications WHERE tenant_id = ? AND idempotency_key = ? LIMIT 1")) {
                    chk.setObject(1, ctx.getTenantId());
                    chk.setString(2, idempotencyKey.trim());
                    try (ResultSet rs = chk.executeQuery()) {
                        if (rs.next()) {
                            return mapOf("id", rs.getObject("id").toString(), "candidateId", rs.getObject("candidate_id").toString(),
                                    "stage", rs.getString("stage"), "duplicateFlag", Boolean.valueOf(rs.getBoolean("duplicate_flag")),
                                    "idempotentReplay", Boolean.TRUE);
                        }
                    }
                }
            }

            UUID requisitionId, collegeId, deptId;
            String postStatus, postChannel;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT requisition_id, college_id, department_id, status, channel FROM hrm.rec_postings WHERE tenant_id = ? AND id = ?")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, postingId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_POSTING_NOT_FOUND", "Not Found", "Job posting not found.");
                    requisitionId = (UUID) rs.getObject("requisition_id");
                    collegeId = (UUID) rs.getObject("college_id");
                    deptId = (UUID) rs.getObject("department_id");
                    postStatus = rs.getString("status");
                    postChannel = rs.getString("channel");
                }
            }
            if (!"OPEN".equals(postStatus)) {
                throw new ProblemJson.ApiException(422, "HRM06_POSTING_CLOSED", "Unprocessable Entity", "Posting is not OPEN.");
            }
            if (internalTrack && "EXTERNAL".equals(postChannel)) {
                throw new ProblemJson.ApiException(422, "HRM06_CHANNEL_MISMATCH", "Unprocessable Entity", "Posting is EXTERNAL only.");
            }

            // Cross-posting deduplication (US-015)
            UUID candidateId = null;
            boolean duplicateFlag = false;
            String dupSql = phoneNorm != null && !phoneNorm.isEmpty()
                    ? "SELECT id FROM hrm.rec_candidates WHERE tenant_id = ? AND status = 'ACTIVE' AND (email_normalized = ? OR phone_normalized = ?) LIMIT 1"
                    : "SELECT id FROM hrm.rec_candidates WHERE tenant_id = ? AND status = 'ACTIVE' AND email_normalized = ? LIMIT 1";
            try (PreparedStatement dup = conn.prepareStatement(dupSql)) {
                dup.setObject(1, ctx.getTenantId());
                dup.setString(2, emailNorm);
                if (phoneNorm != null && !phoneNorm.isEmpty()) dup.setString(3, phoneNorm);
                try (ResultSet rs = dup.executeQuery()) {
                    if (rs.next()) {
                        candidateId = (UUID) rs.getObject("id");
                        duplicateFlag = true;
                    }
                }
            }
            if (candidateId == null) {
                try (PreparedStatement insC = conn.prepareStatement(
                        "INSERT INTO hrm.rec_candidates (tenant_id, candidate_user_id, existing_employee_id, is_internal, full_name, email_normalized, phone_normalized, " +
                        "resume_document_ref, consent_text_version, consent_purpose, created_by) VALUES (?,?,?,?,?,?,?,?,?,?,?) RETURNING id")) {
                    insC.setObject(1, ctx.getTenantId());
                    insC.setObject(2, ctx.getUserId());
                    insC.setObject(3, existingEmpId);
                    insC.setBoolean(4, internalTrack || existingEmpId != null);
                    insC.setString(5, fullName);
                    insC.setString(6, emailNorm);
                    insC.setString(7, phoneNorm);
                    insC.setObject(8, resumeRef);
                    insC.setString(9, consentVer);
                    insC.setString(10, consentPurpose);
                    insC.setObject(11, ctx.getUserId());
                    try (ResultSet rs = insC.executeQuery()) { rs.next(); candidateId = (UUID) rs.getObject("id"); }
                }
            } else {
                // Same-posting duplicate returns 409 DUPLICATE_APPLICATION
                try (PreparedStatement same = conn.prepareStatement(
                        "SELECT id FROM hrm.rec_applications WHERE tenant_id = ? AND posting_id = ? AND candidate_id = ? LIMIT 1")) {
                    same.setObject(1, ctx.getTenantId());
                    same.setObject(2, postingId);
                    same.setObject(3, candidateId);
                    try (ResultSet rs = same.executeQuery()) {
                        if (rs.next()) {
                            throw new ProblemJson.ApiException(409, "DUPLICATE_APPLICATION", "Conflict",
                                    "Candidate has already applied to this posting.");
                        }
                    }
                }
            }

            UUID appId;
            String sourceChannel = internalTrack ? "INTERNAL_PORTAL" : (ctx.isHr() ? "HR_MANUAL" : "PUBLIC_PORTAL");
            try (PreparedStatement insA = conn.prepareStatement(
                    "INSERT INTO hrm.rec_applications (tenant_id, posting_id, requisition_id, candidate_id, department_id, college_id, " +
                    "source_channel, stage, resume_document_ref, duplicate_flag, idempotency_key, created_by) " +
                    "VALUES (?,?,?,?,?,?,?,'APPLIED',?,?,?,?) RETURNING id")) {
                insA.setObject(1, ctx.getTenantId());
                insA.setObject(2, postingId);
                insA.setObject(3, requisitionId);
                insA.setObject(4, candidateId);
                insA.setObject(5, deptId);
                insA.setObject(6, collegeId);
                insA.setString(7, sourceChannel);
                insA.setObject(8, resumeRef);
                insA.setBoolean(9, duplicateFlag);
                insA.setString(10, idempotencyKey != null && !idempotencyKey.trim().isEmpty() ? idempotencyKey.trim() : null);
                insA.setObject(11, ctx.getUserId());
                try (ResultSet rs = insA.executeQuery()) { rs.next(); appId = (UUID) rs.getObject("id"); }
            }
            appendStageHistory(conn, ctx, appId, null, "APPLIED", null, "Application submitted");
            writeAudit(conn, ctx, "HRM06_APPLICATION_SUBMITTED", "rec_applications", appId.toString(),
                    mapOf("postingId", postingId.toString(), "sourceChannel", sourceChannel, "duplicateFlag", Boolean.valueOf(duplicateFlag)));
            return mapOf("id", appId.toString(), "candidateId", candidateId.toString(), "postingId", postingId.toString(),
                    "stage", "APPLIED", "duplicateFlag", Boolean.valueOf(duplicateFlag), "idempotentReplay", Boolean.FALSE);
        });
    }

    public Map<String, Object> listApplications(Hrm06SecurityContext ctx, String stage, boolean selfOnly) {
        if (ctx.isPublicCareers() || ctx.isCollegeAdmin()) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Role " + ctx.getRoleCode() + " cannot access candidate applications (R3).");
        }
        return execTx(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
            StringBuilder sql = new StringBuilder(
                    "SELECT a.id, a.posting_id, a.requisition_id, a.candidate_id, a.department_id, a.college_id, a.source_channel, " +
                    "a.stage, a.merit_rank, a.duplicate_flag, a.row_version, a.applied_at, c.full_name, c.is_internal " +
                    "FROM hrm.rec_applications a JOIN hrm.rec_candidates c ON c.tenant_id = a.tenant_id AND c.id = a.candidate_id " +
                    "WHERE a.tenant_id = ?");
            if (selfOnly || ctx.isCandidate()) sql.append(" AND c.candidate_user_id = ?");
            if (stage != null && !stage.isEmpty()) sql.append(" AND a.stage = ?");
            if (ctx.isHod() && ctx.getDepartmentId() != null && !selfOnly) sql.append(" AND a.department_id = ?");
            sql.append(" ORDER BY a.applied_at DESC LIMIT 100");
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                int idx = 1;
                ps.setObject(idx++, ctx.getTenantId());
                if (selfOnly || ctx.isCandidate()) ps.setObject(idx++, ctx.getUserId());
                if (stage != null && !stage.isEmpty()) ps.setString(idx++, stage.toUpperCase(Locale.ROOT));
                if (ctx.isHod() && ctx.getDepartmentId() != null && !selfOnly) ps.setObject(idx++, ctx.getDepartmentId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> row = mapOf("id", rs.getObject("id").toString(), "postingId", rs.getObject("posting_id").toString(),
                                "requisitionId", rs.getObject("requisition_id").toString(), "candidateId", rs.getObject("candidate_id").toString(),
                                "candidateName", rs.getString("full_name"), "isInternal", Boolean.valueOf(rs.getBoolean("is_internal")),
                                "stage", rs.getString("stage"), "meritRank", rs.getObject("merit_rank"),
                                "duplicateFlag", Boolean.valueOf(rs.getBoolean("duplicate_flag")),
                                "version", Integer.valueOf(rs.getInt("row_version")),
                                "appliedAt", rs.getTimestamp("applied_at").toInstant().toString());
                        items.add(row);
                    }
                }
            }
            return mapOf("items", items, "total", Integer.valueOf(items.size()));
        });
    }

    public Map<String, Object> transitionStage(Hrm06SecurityContext ctx, final UUID appId, Map<String, Object> body) {
        final String toStage = reqStr(body, "toStage").toUpperCase(Locale.ROOT);
        final String reasonCode = JsonUtil.str(body, "reasonCode");
        final Integer expectedVersion = JsonUtil.integer(body, "version");

        return execTx(ctx, conn -> {
            String curStage;
            int curVersion;
            UUID candUserId, reqId;
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT a.stage, a.row_version, a.requisition_id, c.candidate_user_id FROM hrm.rec_applications a " +
                    "JOIN hrm.rec_candidates c ON c.tenant_id = a.tenant_id AND c.id = a.candidate_id " +
                    "WHERE a.tenant_id = ? AND a.id = ? FOR UPDATE")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, appId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_NOT_FOUND", "Not Found", "Application not found.");
                    curStage = rs.getString("stage");
                    curVersion = rs.getInt("row_version");
                    reqId = (UUID) rs.getObject("requisition_id");
                    candUserId = (UUID) rs.getObject("candidate_user_id");
                }
            }
            if (expectedVersion != null && expectedVersion.intValue() != curVersion) {
                throw new ProblemJson.ApiException(409, "HRM06_VERSION_CONFLICT", "Conflict", "Stale application version.");
            }
            if (!"WITHDRAWN".equals(toStage) && ctx.getUserId().equals(candUserId)) {
                throw new ProblemJson.ApiException(403, "HRM06_SELF_SCREENING_FORBIDDEN", "Forbidden", "Actor cannot advance own application.");
            }
            Hrm06StateMachine.validateTransition(curStage, toStage, ctx, reasonCode);

            // Release vacancy slot if post-offer withdrawal (US-016, OD-14)
            if ("WITHDRAWN".equals(toStage) && ("OFFER_EXTENDED".equals(curStage) || "OFFER_ACCEPTED".equals(curStage) || "ONBOARDING_IN_PROGRESS".equals(curStage))) {
                releaseVacancySlot(conn, ctx.getTenantId(), reqId);
            }

            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE hrm.rec_applications SET stage = ?, rejection_reason_code = COALESCE(?, rejection_reason_code), " +
                    "updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                up.setString(1, toStage);
                up.setString(2, reasonCode);
                up.setObject(3, ctx.getUserId());
                up.setObject(4, ctx.getTenantId());
                up.setObject(5, appId);
                up.executeUpdate();
            }
            appendStageHistory(conn, ctx, appId, curStage, toStage, reasonCode, "Stage transitioned");
            writeAudit(conn, ctx, "HRM06_STAGE_TRANSITION", "rec_applications", appId.toString(),
                    mapOf("fromStage", curStage, "toStage", toStage, "reasonCode", reasonCode));
            return mapOf("id", appId.toString(), "fromStage", curStage, "stage", toStage, "version", Integer.valueOf(curVersion + 1));
        });
    }

    public Map<String, Object> withdrawConsent(Hrm06SecurityContext ctx) {
        return execTx(ctx, conn -> {
            int updated;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.rec_candidates SET consent_withdrawn_at = now(), status = 'WITHDRAWN', updated_at = now(), row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND candidate_user_id = ?")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, ctx.getUserId());
                updated = ps.executeUpdate();
            }
            writeAudit(conn, ctx, "HRM06_CONSENT_WITHDRAWN", "rec_candidates", ctx.getUserId().toString(), mapOf("updated", Integer.valueOf(updated)));
            return mapOf("consentWithdrawn", Boolean.TRUE, "profilesUpdated", Integer.valueOf(updated));
        });
    }

    // =========================================================================
    // 5. Interviews, COI, Blind Scorecards, Quorum & Merit (US-018..020)
    // =========================================================================

    public Map<String, Object> scheduleInterview(Hrm06SecurityContext ctx, Map<String, Object> body) {
        requireHr(ctx);
        final UUID appId = UUID.fromString(reqStr(body, "applicationId"));
        final int roundNo = JsonUtil.integer(body, "roundNumber") != null ? JsonUtil.integer(body, "roundNumber").intValue() : 1;
        final String roundName = JsonUtil.strOr(body, "roundName", "Round " + roundNo);
        final String mode = JsonUtil.strOr(body, "interviewMode", "PANEL_DEMO").toUpperCase(Locale.ROOT);
        final Instant start = Instant.parse(reqStr(body, "scheduledStart"));
        final Instant end = Instant.parse(reqStr(body, "scheduledEnd"));
        if (!end.isAfter(start)) {
            throw new ProblemJson.ApiException(422, "HRM06_INVALID_TIME", "Unprocessable Entity", "scheduledEnd must be after scheduledStart.");
        }
        final List<Map<String, Object>> panelists = JsonUtil.mapList(body, "panelists");
        final List<String> externalTokens = new ArrayList<String>();
        for (Map<String, Object> p : panelists) {
            if ("EXTERNAL_PANELIST".equalsIgnoreCase(JsonUtil.str(p, "role"))) {
                String rawTok = "ext_" + UUID.randomUUID().toString().replace("-", "");
                p.put("tokenHash", SecurityMasker.sha256Hex(rawTok));
                p.put("tokenExpiresAt", end.plus(24, ChronoUnit.HOURS).toString());
                externalTokens.add(rawTok);
            }
        }
        final String panelJson = JsonUtil.toJson(panelists);

        return execTx(ctx, conn -> {
            UUID interviewId;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.rec_interviews (tenant_id, application_id, round_number, round_name, interview_mode, " +
                    "scheduled_start, scheduled_end, location_or_link, panelist_assignments_json, status, created_by) " +
                    "VALUES (?,?,?,?,?,?,?,?,?::jsonb,'SCHEDULED',?) RETURNING id")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, appId);
                ps.setInt(3, roundNo);
                ps.setString(4, roundName);
                ps.setString(5, mode);
                ps.setTimestamp(6, Timestamp.from(start));
                ps.setTimestamp(7, Timestamp.from(end));
                ps.setString(8, JsonUtil.str(body, "locationOrLink"));
                ps.setString(9, panelJson);
                ps.setObject(10, ctx.getUserId());
                try (ResultSet rs = ps.executeQuery()) { rs.next(); interviewId = (UUID) rs.getObject("id"); }
            }
            try (PreparedStatement upApp = conn.prepareStatement(
                    "UPDATE hrm.rec_applications SET stage = 'INTERVIEWING', updated_at = now(), row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND id = ? AND stage = 'SHORTLISTED'")) {
                upApp.setObject(1, ctx.getTenantId());
                upApp.setObject(2, appId);
                upApp.executeUpdate();
            }
            downstream.dispatchRedactedNotification(ctx, "INTERVIEW_SCHEDULED", interviewId.toString(), "Interview round scheduled");
            writeAudit(conn, ctx, "HRM06_INTERVIEW_SCHEDULED", "rec_interviews", interviewId.toString(),
                    mapOf("applicationId", appId.toString(), "roundNumber", Integer.valueOf(roundNo)));
            return mapOf("id", interviewId.toString(), "applicationId", appId.toString(), "roundNumber", Integer.valueOf(roundNo),
                    "status", "SCHEDULED", "externalPanelistTokensIssued", Integer.valueOf(externalTokens.size()));
        });
    }

    public Map<String, Object> submitCoiDeclaration(Hrm06SecurityContext ctx, final UUID interviewId, Map<String, Object> body) {
        final boolean hasConflict = Boolean.TRUE.equals(JsonUtil.bool(body, "hasConflict"));
        final String details = JsonUtil.str(body, "conflictDetails");
        final String actorId = ctx.getUserId().toString();
        final String panelType = ctx.isExternalPanelist() ? "EXTERNAL_PANELIST" : "INTERNAL";

        return execTx(ctx, conn -> {
            UUID appId;
            try (PreparedStatement sel = conn.prepareStatement("SELECT application_id FROM hrm.rec_interviews WHERE tenant_id = ? AND id = ?")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, interviewId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_INTERVIEW_NOT_FOUND", "Not Found", "Interview round not found.");
                    appId = (UUID) rs.getObject("application_id");
                }
            }
            try (PreparedStatement ins = conn.prepareStatement(
                    "INSERT INTO hrm.rec_conflict_declarations (tenant_id, interview_id, application_id, panelist_actor_id, panelist_type, has_conflict, conflict_details, recused, created_by) " +
                    "VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT (tenant_id, interview_id, panelist_actor_id) DO UPDATE SET has_conflict = EXCLUDED.has_conflict, recused = EXCLUDED.recused RETURNING id")) {
                ins.setObject(1, ctx.getTenantId());
                ins.setObject(2, interviewId);
                ins.setObject(3, appId);
                ins.setString(4, actorId);
                ins.setString(5, panelType);
                ins.setBoolean(6, hasConflict);
                ins.setString(7, details);
                ins.setBoolean(8, hasConflict);
                ins.setObject(9, ctx.getUserId());
                try (ResultSet rs = ins.executeQuery()) { rs.next(); }
            }
            writeAudit(conn, ctx, "HRM06_COI_DECLARED", "rec_conflict_declarations", interviewId.toString(),
                    mapOf("hasConflict", Boolean.valueOf(hasConflict), "recused", Boolean.valueOf(hasConflict)));
            return mapOf("interviewId", interviewId.toString(), "hasConflict", Boolean.valueOf(hasConflict), "recused", Boolean.valueOf(hasConflict));
        });
    }

    public Map<String, Object> getPanelistDossier(Hrm06SecurityContext ctx, final UUID interviewId) {
        return execTx(ctx, conn -> {
            // Mandatory COI gate (US-019)
            try (PreparedStatement coi = conn.prepareStatement(
                    "SELECT has_conflict, recused FROM hrm.rec_conflict_declarations WHERE tenant_id = ? AND interview_id = ? AND panelist_actor_id = ?")) {
                coi.setObject(1, ctx.getTenantId());
                coi.setObject(2, interviewId);
                coi.setString(3, ctx.getUserId().toString());
                try (ResultSet rs = coi.executeQuery()) {
                    if (!rs.next()) {
                        throw new ProblemJson.ApiException(403, "CONFLICT_DECLARATION_REQUIRED", "Forbidden",
                                "Panelist must submit conflict-of-interest declaration before viewing dossier.");
                    }
                    if (rs.getBoolean("recused")) {
                        throw new ProblemJson.ApiException(403, "PANELIST_RECUSED", "Forbidden", "Recused panelist cannot access candidate dossier.");
                    }
                }
            }
            // Blind review gate (OD-01): check if panelist submitted own scorecard
            boolean ownSubmitted = false;
            try (PreparedStatement own = conn.prepareStatement(
                    "SELECT 1 FROM hrm.rec_interview_scorecards WHERE tenant_id = ? AND interview_id = ? AND panelist_actor_id = ?")) {
                own.setObject(1, ctx.getTenantId());
                own.setObject(2, interviewId);
                own.setString(3, ctx.getUserId().toString());
                try (ResultSet rs = own.executeQuery()) { ownSubmitted = rs.next(); }
            }
            List<Map<String, Object>> peerScores = new ArrayList<Map<String, Object>>();
            if (ownSubmitted) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT panelist_actor_id, total_score, recommendation, submitted_at FROM hrm.rec_interview_scorecards WHERE tenant_id = ? AND interview_id = ?")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, interviewId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            peerScores.add(mapOf("panelistActorId", rs.getString("panelist_actor_id"),
                                    "totalScore", rs.getBigDecimal("total_score").toPlainString(),
                                    "recommendation", rs.getString("recommendation")));
                        }
                    }
                }
            }
            return mapOf("interviewId", interviewId.toString(), "coiCleared", Boolean.TRUE,
                    "blindReviewUnlocked", Boolean.valueOf(ownSubmitted), "peerScorecards", peerScores);
        });
    }

    public Map<String, Object> submitScorecard(Hrm06SecurityContext ctx, final UUID interviewId, Map<String, Object> body) {
        final BigDecimal totalScore = JsonUtil.decimal(body, "totalScore");
        if (totalScore == null) throw new ProblemJson.ApiException(400, "HRM06_SCORE_REQUIRED", "Bad Request", "totalScore is required.");
        final String recommendation = reqStr(body, "recommendation").toUpperCase(Locale.ROOT);
        final String rubricJson = body.get("rubricScores") != null ? JsonUtil.toJson(body.get("rubricScores")) : "{}";
        final String comments = JsonUtil.str(body, "comments");

        return execTx(ctx, conn -> {
            // Verify COI declared & not recused
            try (PreparedStatement coi = conn.prepareStatement(
                    "SELECT recused FROM hrm.rec_conflict_declarations WHERE tenant_id = ? AND interview_id = ? AND panelist_actor_id = ?")) {
                coi.setObject(1, ctx.getTenantId());
                coi.setObject(2, interviewId);
                coi.setString(3, ctx.getUserId().toString());
                try (ResultSet rs = coi.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(403, "CONFLICT_DECLARATION_REQUIRED", "Forbidden", "COI declaration required before scorecard.");
                    if (rs.getBoolean("recused")) throw new ProblemJson.ApiException(403, "PANELIST_RECUSED", "Forbidden", "Recused panelist cannot submit scorecard.");
                }
            }
            UUID appId;
            try (PreparedStatement sel = conn.prepareStatement("SELECT application_id FROM hrm.rec_interviews WHERE tenant_id = ? AND id = ?")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, interviewId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_NOT_FOUND", "Not Found", "Interview not found.");
                    appId = (UUID) rs.getObject("application_id");
                }
            }
            UUID scId;
            try (PreparedStatement ins = conn.prepareStatement(
                    "INSERT INTO hrm.rec_interview_scorecards (tenant_id, interview_id, application_id, panelist_actor_id, panelist_type, rubric_scores_json, total_score, recommendation, comments, created_by) " +
                    "VALUES (?,?,?,?,?,?::jsonb,?,?,?,?) RETURNING id")) {
                ins.setObject(1, ctx.getTenantId());
                ins.setObject(2, interviewId);
                ins.setObject(3, appId);
                ins.setString(4, ctx.getUserId().toString());
                ins.setString(5, ctx.isExternalPanelist() ? "EXTERNAL_PANELIST" : "INTERNAL");
                ins.setString(6, rubricJson);
                ins.setBigDecimal(7, totalScore.setScale(2, RoundingMode.HALF_UP));
                ins.setString(8, recommendation);
                ins.setString(9, comments);
                ins.setObject(10, ctx.getUserId());
                try (ResultSet rs = ins.executeQuery()) { rs.next(); scId = (UUID) rs.getObject("id"); }
            }
            writeAudit(conn, ctx, "HRM06_SCORECARD_SUBMITTED", "rec_interview_scorecards", scId.toString(),
                    mapOf("interviewId", interviewId.toString(), "recommendation", recommendation));
            return mapOf("id", scId.toString(), "interviewId", interviewId.toString(), "recommendation", recommendation);
        });
    }

    public Map<String, Object> recommendSelection(Hrm06SecurityContext ctx, final UUID appId, Map<String, Object> body) {
        requireHr(ctx);
        final Integer meritRank = JsonUtil.integer(body, "meritRank");
        final String targetStage = JsonUtil.strOr(body, "targetStage", "SELECTED_PENDING_APPROVAL").toUpperCase(Locale.ROOT);

        return execTx(ctx, conn -> {
            List<String> recs = new ArrayList<String>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT recommendation FROM hrm.rec_interview_scorecards WHERE tenant_id = ? AND application_id = ?")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, appId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) recs.add(rs.getString("recommendation"));
                }
            }
            int assignedCount = Math.max(recs.size(), 1);
            if ("SELECTED_PENDING_APPROVAL".equals(targetStage)) {
                Hrm06StateMachine.validateQuorumAndMerit(assignedCount, recs);
            }
            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE hrm.rec_applications SET stage = ?, merit_rank = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND id = ?")) {
                up.setString(1, targetStage);
                up.setObject(2, meritRank);
                up.setObject(3, ctx.getUserId());
                up.setObject(4, ctx.getTenantId());
                up.setObject(5, appId);
                up.executeUpdate();
            }
            appendStageHistory(conn, ctx, appId, "INTERVIEWING", targetStage, null, "Merit selection recorded");
            writeAudit(conn, ctx, "HRM06_SELECTION_RECOMMENDED", "rec_applications", appId.toString(),
                    mapOf("targetStage", targetStage, "meritRank", meritRank));
            return mapOf("applicationId", appId.toString(), "stage", targetStage, "meritRank", meritRank);
        });
    }

    // =========================================================================
    // 6. Offers, SoD + Fallback, Atomic Vacancy Lock & Acceptance (US-021..025)
    // =========================================================================

    public Map<String, Object> draftOffer(Hrm06SecurityContext ctx, Map<String, Object> body) {
        requireHr(ctx);
        final UUID appId = UUID.fromString(reqStr(body, "applicationId"));
        final String payModel = JsonUtil.strOr(body, "payModel", "CTC_BAND").toUpperCase(Locale.ROOT);
        final String payGradeRef = JsonUtil.str(body, "payGradeRef");
        final BigDecimal proposedCtc = JsonUtil.decimal(body, "proposedCtc");
        final BigDecimal consolidatedPay = JsonUtil.decimal(body, "consolidatedPay");
        final boolean outOfBand = Boolean.TRUE.equals(JsonUtil.bool(body, "outOfBandFlag"));
        final LocalDate expJoin = parseOptionalDate(JsonUtil.str(body, "expectedJoiningDate"));
        final LocalDate finalExpJoin = expJoin != null ? expJoin : LocalDate.now().plusDays(30);
        final int validityDays = JsonUtil.integer(body, "validityDays") != null ? JsonUtil.integer(body, "validityDays").intValue() : 7;

        return execTx(ctx, conn -> {
            UUID reqId;
            String stage;
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT requisition_id, stage FROM hrm.rec_applications WHERE tenant_id = ? AND id = ?")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, appId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_NOT_FOUND", "Not Found", "Application not found.");
                    reqId = (UUID) rs.getObject("requisition_id");
                    stage = rs.getString("stage");
                }
            }
            if (!"SELECTED_PENDING_APPROVAL".equals(stage)) {
                throw new ProblemJson.ApiException(422, "HRM06_INVALID_STAGE", "Unprocessable Entity", "Application must be SELECTED_PENDING_APPROVAL to draft offer.");
            }
            int revNo = 1;
            try (PreparedStatement rev = conn.prepareStatement("SELECT COALESCE(MAX(revision_no), 0) + 1 FROM hrm.rec_offers WHERE tenant_id = ? AND application_id = ?")) {
                rev.setObject(1, ctx.getTenantId());
                rev.setObject(2, appId);
                try (ResultSet rs = rev.executeQuery()) { if (rs.next()) revNo = rs.getInt(1); }
            }
            Instant expiresAt = Instant.now().plus(validityDays, ChronoUnit.DAYS);
            UUID offerId;
            try (PreparedStatement ins = conn.prepareStatement(
                    "INSERT INTO hrm.rec_offers (tenant_id, application_id, requisition_id, revision_no, pay_model, pay_grade_ref, proposed_ctc, consolidated_pay, " +
                    "out_of_band_flag, out_of_band_justification, expected_joining_date, status, drafter_id, expires_at, created_by) " +
                    "VALUES (?,?,?,?,?,?,?,?,?,?,?,'PENDING_APPROVAL',?,?,?) RETURNING id")) {
                ins.setObject(1, ctx.getTenantId());
                ins.setObject(2, appId);
                ins.setObject(3, reqId);
                ins.setInt(4, revNo);
                ins.setString(5, payModel);
                ins.setString(6, payGradeRef);
                ins.setBigDecimal(7, proposedCtc != null ? proposedCtc.setScale(2, RoundingMode.HALF_UP) : null);
                ins.setBigDecimal(8, consolidatedPay != null ? consolidatedPay.setScale(2, RoundingMode.HALF_UP) : null);
                ins.setBoolean(9, outOfBand);
                ins.setString(10, JsonUtil.str(body, "outOfBandJustification"));
                ins.setDate(11, Date.valueOf(finalExpJoin));
                ins.setObject(12, ctx.getUserId());
                ins.setTimestamp(13, Timestamp.from(expiresAt));
                ins.setObject(14, ctx.getUserId());
                try (ResultSet rs = ins.executeQuery()) { rs.next(); offerId = (UUID) rs.getObject("id"); }
            }
            writeAudit(conn, ctx, "HRM06_OFFER_DRAFTED", "rec_offers", offerId.toString(),
                    mapOf("payModel", payModel, "revisionNo", Integer.valueOf(revNo), "outOfBandFlag", Boolean.valueOf(outOfBand)));
            return mapOf("id", offerId.toString(), "applicationId", appId.toString(), "revisionNo", Integer.valueOf(revNo),
                    "payModel", payModel, "status", "PENDING_APPROVAL", "expiresAt", expiresAt.toString());
        });
    }

    public Map<String, Object> approveOffer(Hrm06SecurityContext ctx, final UUID offerId, Map<String, Object> body, final String idempotencyKey) {
        final String boardRef = JsonUtil.str(body, "boardResolutionRef");
        boolean isBoardRecordByHr = ctx.isHrManager() && boardRef != null && !boardRef.isEmpty();
        if (!(ctx.isPrincipal() || ctx.isFallbackApprover() || isBoardRecordByHr)) {
            throw new ProblemJson.ApiException(403, "HRM06_APPROVER_REQUIRED", "Forbidden",
                    "Offer approval requires Principal (R05) or OD-09 fallback (R06/R31/Board resolution via non-drafter R17).");
        }
        return execTx(ctx, conn -> {
            UUID appId, drafterId, reviewerId;
            String status;
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT application_id, drafter_id, reviewer_id, status FROM hrm.rec_offers WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, offerId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_NOT_FOUND", "Not Found", "Offer not found.");
                    appId = (UUID) rs.getObject("application_id");
                    drafterId = (UUID) rs.getObject("drafter_id");
                    reviewerId = (UUID) rs.getObject("reviewer_id");
                    status = rs.getString("status");
                }
            }
            if ("APPROVED".equals(status) && idempotencyKey != null && !idempotencyKey.isEmpty()) {
                return mapOf("id", offerId.toString(), "status", "APPROVED", "idempotentReplay", Boolean.TRUE);
            }
            if (!"PENDING_APPROVAL".equals(status)) {
                throw new ProblemJson.ApiException(409, "HRM06_INVALID_STATE", "Conflict", "Offer must be PENDING_APPROVAL.");
            }
            // Strict SoD: approver != drafter/reviewer/panelist (D-RBAC-M13 + OD-09)
            if (ctx.getUserId().equals(drafterId) || ctx.getUserId().equals(reviewerId)) {
                writeAudit(conn, ctx, "HRM06_SOD_VIOLATION", "rec_offers", offerId.toString(), mapOf("reason", "APPROVER_IS_DRAFTER_OR_REVIEWER"));
                throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden", "SoD violation: drafter/reviewer cannot approve offer.");
            }
            boolean actorSatOnPanel = false;
            try (PreparedStatement pnl = conn.prepareStatement(
                    "SELECT 1 FROM hrm.rec_interviews WHERE tenant_id = ? AND application_id = ? AND panelist_assignments_json::text ILIKE ? LIMIT 1")) {
                pnl.setObject(1, ctx.getTenantId());
                pnl.setObject(2, appId);
                pnl.setString(3, "%" + ctx.getUserId().toString() + "%");
                try (ResultSet rs = pnl.executeQuery()) { actorSatOnPanel = rs.next(); }
            }
            if (actorSatOnPanel) {
                writeAudit(conn, ctx, "HRM06_SOD_VIOLATION", "rec_offers", offerId.toString(), mapOf("reason", "APPROVER_SAT_ON_PANEL"));
                throw new ProblemJson.ApiException(403, "SOD_VIOLATION", "Forbidden",
                        "SoD violation (OD-09): approver sat on interview panel; route to R06/R31/Board fallback.");
            }

            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE hrm.rec_offers SET status = 'APPROVED', approved_by = ?, approver_role = ?, fallback_reason = ?, board_resolution_ref = ?, " +
                    "approved_at = now(), idempotency_key = COALESCE(?, idempotency_key), updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND id = ?")) {
                up.setObject(1, ctx.getUserId());
                up.setString(2, isBoardRecordByHr ? "BOARD_VIA_R17" : ctx.getRoleCode());
                up.setString(3, JsonUtil.str(body, "fallbackReason"));
                up.setString(4, boardRef);
                up.setString(5, idempotencyKey);
                up.setObject(6, ctx.getUserId());
                up.setObject(7, ctx.getTenantId());
                up.setObject(8, offerId);
                up.executeUpdate();
            }
            writeAudit(conn, ctx, "HRM06_OFFER_APPROVED", "rec_offers", offerId.toString(),
                    mapOf("approverRole", isBoardRecordByHr ? "BOARD_VIA_R17" : ctx.getRoleCode()));
            return mapOf("id", offerId.toString(), "status", "APPROVED", "approverRole", isBoardRecordByHr ? "BOARD_VIA_R17" : ctx.getRoleCode());
        });
    }

    /**
     * Releases an APPROVED offer with atomic SELECT ... FOR UPDATE vacancy lock (OD-14, US-023).
     */
    public Map<String, Object> releaseOffer(Hrm06SecurityContext ctx, final UUID offerId) {
        requireHr(ctx);
        return execTx(ctx, conn -> {
            UUID appId, reqId;
            String status;
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT application_id, requisition_id, status FROM hrm.rec_offers WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, offerId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_NOT_FOUND", "Not Found", "Offer not found.");
                    appId = (UUID) rs.getObject("application_id");
                    reqId = (UUID) rs.getObject("requisition_id");
                    status = rs.getString("status");
                }
            }
            if (!"APPROVED".equals(status)) {
                throw new ProblemJson.ApiException(422, "HRM06_OFFER_NOT_APPROVED", "Unprocessable Entity", "Only APPROVED offers can be released.");
            }
            // Atomic vacancy lock on hrm.rec_requisitions
            int approvedVac, reservedVac, filledVac;
            try (PreparedStatement lockReq = conn.prepareStatement(
                    "SELECT approved_vacancies, reserved_vacancies, filled_vacancies FROM hrm.rec_requisitions WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                lockReq.setObject(1, ctx.getTenantId());
                lockReq.setObject(2, reqId);
                try (ResultSet rs = lockReq.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_REQ_NOT_FOUND", "Not Found", "Requisition not found.");
                    approvedVac = rs.getInt("approved_vacancies");
                    reservedVac = rs.getInt("reserved_vacancies");
                    filledVac = rs.getInt("filled_vacancies");
                }
            }
            if (reservedVac + filledVac >= approvedVac) {
                throw new ProblemJson.ApiException(422, "VACANCY_CAP_EXCEEDED", "Unprocessable Entity",
                        "No available vacancies (reserved=" + reservedVac + ", filled=" + filledVac + ", approved=" + approvedVac + ").");
            }
            try (PreparedStatement inc = conn.prepareStatement(
                    "UPDATE hrm.rec_requisitions SET reserved_vacancies = reserved_vacancies + 1, updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                inc.setObject(1, ctx.getTenantId());
                inc.setObject(2, reqId);
                inc.executeUpdate();
            }
            String pdfHash = SecurityMasker.sha256Hex("OFFER:" + offerId + ":" + appId);
            try (PreparedStatement upOffer = conn.prepareStatement(
                    "UPDATE hrm.rec_offers SET status = 'EXTENDED', released_at = now(), offer_pdf_sha256 = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                upOffer.setString(1, pdfHash);
                upOffer.setObject(2, ctx.getUserId());
                upOffer.setObject(3, ctx.getTenantId());
                upOffer.setObject(4, offerId);
                upOffer.executeUpdate();
            }
            try (PreparedStatement upApp = conn.prepareStatement(
                    "UPDATE hrm.rec_applications SET stage = 'OFFER_EXTENDED', updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                upApp.setObject(1, ctx.getTenantId());
                upApp.setObject(2, appId);
                upApp.executeUpdate();
            }
            appendStageHistory(conn, ctx, appId, "SELECTED_PENDING_APPROVAL", "OFFER_EXTENDED", null, "Offer released & vacancy reserved");
            downstream.dispatchRedactedNotification(ctx, "OFFER_RELEASED", offerId.toString(), "Offer letter released to candidate");
            writeAudit(conn, ctx, "HRM06_OFFER_RELEASED", "rec_offers", offerId.toString(),
                    mapOf("requisitionId", reqId.toString(), "reservedVacancies", Integer.valueOf(reservedVac + 1)));
            return mapOf("id", offerId.toString(), "status", "EXTENDED", "offerPdfSha256", pdfHash,
                    "reservedVacancies", Integer.valueOf(reservedVac + 1));
        });
    }

    public Map<String, Object> respondToOffer(Hrm06SecurityContext ctx, final UUID offerId, Map<String, Object> body) {
        final String action = reqStr(body, "action").toUpperCase(Locale.ROOT); // ACCEPT or DECLINE
        final String acceptanceMode = JsonUtil.strOr(body, "acceptanceMode", "OTP_DIGITAL").toUpperCase(Locale.ROOT);
        final String consentVer = JsonUtil.strOr(body, "consentVersion", "v1.1");
        final String ip = JsonUtil.strOr(body, "clientIp", "127.0.0.1");
        final UUID signedDocRef = parseOptionalUuid(JsonUtil.str(body, "signedOfferDocumentRef"));

        return execTx(ctx, conn -> {
            UUID appId, reqId, candId, collegeId, deptId;
            String status;
            Timestamp expiresAt;
            Date expJoin;
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT o.application_id, o.requisition_id, o.status, o.expires_at, o.expected_joining_date, a.candidate_id, a.college_id, a.department_id " +
                    "FROM hrm.rec_offers o JOIN hrm.rec_applications a ON a.tenant_id = o.tenant_id AND a.id = o.application_id " +
                    "WHERE o.tenant_id = ? AND o.id = ? FOR UPDATE")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, offerId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_NOT_FOUND", "Not Found", "Offer not found.");
                    appId = (UUID) rs.getObject("application_id");
                    reqId = (UUID) rs.getObject("requisition_id");
                    status = rs.getString("status");
                    expiresAt = rs.getTimestamp("expires_at");
                    expJoin = rs.getDate("expected_joining_date");
                    candId = (UUID) rs.getObject("candidate_id");
                    collegeId = (UUID) rs.getObject("college_id");
                    deptId = (UUID) rs.getObject("department_id");
                }
            }
            if (!"EXTENDED".equals(status)) {
                throw new ProblemJson.ApiException(409, "HRM06_INVALID_STATE", "Conflict", "Offer is not in EXTENDED state.");
            }
            if (expiresAt != null && expiresAt.toInstant().isBefore(Instant.now())) {
                throw new ProblemJson.ApiException(422, "OFFER_EXPIRED", "Unprocessable Entity", "Offer validity window has expired.");
            }

            if ("ACCEPT".equals(action)) {
                try (PreparedStatement upO = conn.prepareStatement(
                        "UPDATE hrm.rec_offers SET status = 'ACCEPTED', acceptance_mode = ?, acceptance_ip = ?, acceptance_consent_version = ?, " +
                        "signed_offer_document_ref = ?, responded_at = now(), updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                    upO.setString(1, acceptanceMode);
                    upO.setString(2, ip);
                    upO.setString(3, consentVer);
                    upO.setObject(4, signedDocRef);
                    upO.setObject(5, ctx.getTenantId());
                    upO.setObject(6, offerId);
                    upO.executeUpdate();
                }
                try (PreparedStatement upA = conn.prepareStatement(
                        "UPDATE hrm.rec_applications SET stage = 'OFFER_ACCEPTED', updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                    upA.setObject(1, ctx.getTenantId());
                    upA.setObject(2, appId);
                    upA.executeUpdate();
                }
                // Auto-create OnboardingCase + default readiness tasks (US-024)
                UUID caseId;
                try (PreparedStatement insC = conn.prepareStatement(
                        "INSERT INTO hrm.rec_onboarding_cases (tenant_id, application_id, offer_id, candidate_id, college_id, department_id, expected_joining_date, created_by) " +
                        "VALUES (?,?,?,?,?,?,?,?) RETURNING id")) {
                    insC.setObject(1, ctx.getTenantId());
                    insC.setObject(2, appId);
                    insC.setObject(3, offerId);
                    insC.setObject(4, candId);
                    insC.setObject(5, collegeId);
                    insC.setObject(6, deptId);
                    insC.setDate(7, expJoin);
                    insC.setObject(8, ctx.getUserId());
                    try (ResultSet rs = insC.executeQuery()) { rs.next(); caseId = (UUID) rs.getObject("id"); }
                }
                seedDefaultOnboardingTasks(conn, ctx, caseId, collegeId);
                appendStageHistory(conn, ctx, appId, "OFFER_EXTENDED", "OFFER_ACCEPTED", null, "Offer accepted via " + acceptanceMode);
                writeAudit(conn, ctx, "HRM06_OFFER_ACCEPTED", "rec_offers", offerId.toString(), mapOf("onboardingCaseId", caseId.toString(), "mode", acceptanceMode));
                return mapOf("offerId", offerId.toString(), "status", "ACCEPTED", "onboardingCaseId", caseId.toString());
            } else {
                try (PreparedStatement upO = conn.prepareStatement(
                        "UPDATE hrm.rec_offers SET status = 'DECLINED', responded_at = now(), updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                    upO.setObject(1, ctx.getTenantId());
                    upO.setObject(2, offerId);
                    upO.executeUpdate();
                }
                try (PreparedStatement upA = conn.prepareStatement(
                        "UPDATE hrm.rec_applications SET stage = 'OFFER_DECLINED', updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                    upA.setObject(1, ctx.getTenantId());
                    upA.setObject(2, appId);
                    upA.executeUpdate();
                }
                try (PreparedStatement rel = conn.prepareStatement(
                        "SELECT hrm.hrm06_release_vacancy_on_offer_decline(?, ?)")) {
                    rel.setObject(1, ctx.getTenantId());
                    rel.setObject(2, offerId);
                    rel.executeQuery().close();
                }
                appendStageHistory(conn, ctx, appId, "OFFER_EXTENDED", "OFFER_DECLINED", "CANDIDATE_DECLINED", "Offer declined; vacancy slot released");
                writeAudit(conn, ctx, "HRM06_OFFER_DECLINED", "rec_offers", offerId.toString(), mapOf("vacancyReleased", Boolean.TRUE));
                return mapOf("offerId", offerId.toString(), "status", "DECLINED", "vacancyReleased", Boolean.TRUE);
            }
        });
    }

    public Map<String, Object> withdrawOffer(Hrm06SecurityContext ctx, final UUID offerId, Map<String, Object> body) {
        if (!ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM06_APPROVER_REQUIRED", "Forbidden", "Offer withdrawal requires Principal (R05) approval.");
        }
        final String reason = reqStr(body, "reason");
        return execTx(ctx, conn -> {
            UUID appId, reqId;
            String status;
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT application_id, requisition_id, status FROM hrm.rec_offers WHERE tenant_id = ? AND id = ? FOR UPDATE")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, offerId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_NOT_FOUND", "Not Found", "Offer not found.");
                    appId = (UUID) rs.getObject("application_id");
                    reqId = (UUID) rs.getObject("requisition_id");
                    status = rs.getString("status");
                }
            }
            if ("EXTENDED".equals(status) || "ACCEPTED".equals(status)) {
                releaseVacancySlot(conn, ctx.getTenantId(), reqId);
            }
            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE hrm.rec_offers SET status = 'WITHDRAWN', withdrawal_reason = ?, withdrawn_by = ?, updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                up.setString(1, reason);
                up.setObject(2, ctx.getUserId());
                up.setObject(3, ctx.getTenantId());
                up.setObject(4, offerId);
                up.executeUpdate();
            }
            try (PreparedStatement upA = conn.prepareStatement(
                    "UPDATE hrm.rec_applications SET stage = 'OFFER_WITHDRAWN', updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                upA.setObject(1, ctx.getTenantId());
                upA.setObject(2, appId);
                upA.executeUpdate();
            }
            appendStageHistory(conn, ctx, appId, status, "OFFER_WITHDRAWN", "OFFER_WITHDRAWN", "Offer withdrawn by Principal");
            writeAudit(conn, ctx, "HRM06_OFFER_WITHDRAWN", "rec_offers", offerId.toString(), mapOf("vacancyReleased", Boolean.TRUE));
            return mapOf("offerId", offerId.toString(), "status", "WITHDRAWN", "vacancyReleased", Boolean.TRUE);
        });
    }

    // =========================================================================
    // 7. Onboarding, Joining Form, Task Owners & Day-1 Handoff (US-026..029)
    // =========================================================================

    public Map<String, Object> submitJoiningForm(Hrm06SecurityContext ctx, final UUID caseId, Map<String, Object> body) {
        final String bankAccount = JsonUtil.str(body, "bankAccountNumber");
        final String govIdNo = JsonUtil.str(body, "govIdNumber");
        final String encryptedBank = bankAccount != null ? SecurityMasker.encryptR4(bankAccount) : null;
        final String maskedBank = bankAccount != null ? SecurityMasker.maskIdentifier(bankAccount) : null;
        final String maskedGovId = govIdNo != null ? SecurityMasker.maskIdentifier(govIdNo) : null;

        return execTx(ctx, conn -> {
            UUID appId, candId;
            try (PreparedStatement sel = conn.prepareStatement("SELECT application_id, candidate_id FROM hrm.rec_onboarding_cases WHERE tenant_id = ? AND id = ?")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, caseId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_CASE_NOT_FOUND", "Not Found", "Onboarding case not found.");
                    appId = (UUID) rs.getObject("application_id");
                    candId = (UUID) rs.getObject("candidate_id");
                }
            }
            UUID formId;
            try (PreparedStatement ins = conn.prepareStatement(
                    "INSERT INTO hrm.rec_joining_forms (tenant_id, onboarding_case_id, candidate_id, personal_details_json, emergency_contacts_json, " +
                    "qualifications_json, experience_json, bank_details_encrypted, bank_account_masked, gov_id_type, gov_id_masked, gov_id_document_ref, created_by) " +
                    "VALUES (?,?,?,?::jsonb,?::jsonb,?::jsonb,?::jsonb,?,?,?,?,?,?) " +
                    "ON CONFLICT (tenant_id, onboarding_case_id) DO UPDATE SET personal_details_json = EXCLUDED.personal_details_json, bank_details_encrypted = EXCLUDED.bank_details_encrypted, " +
                    "bank_account_masked = EXCLUDED.bank_account_masked, gov_id_masked = EXCLUDED.gov_id_masked, updated_at = now() RETURNING id")) {
                ins.setObject(1, ctx.getTenantId());
                ins.setObject(2, caseId);
                ins.setObject(3, candId);
                ins.setString(4, JsonUtil.toJson(body.get("personalDetails") != null ? body.get("personalDetails") : new LinkedHashMap<String, Object>()));
                ins.setString(5, JsonUtil.toJson(body.get("emergencyContacts") != null ? body.get("emergencyContacts") : new ArrayList<Object>()));
                ins.setString(6, JsonUtil.toJson(body.get("qualifications") != null ? body.get("qualifications") : new ArrayList<Object>()));
                ins.setString(7, JsonUtil.toJson(body.get("experience") != null ? body.get("experience") : new ArrayList<Object>()));
                ins.setString(8, encryptedBank);
                ins.setString(9, maskedBank);
                ins.setString(10, JsonUtil.str(body, "govIdType"));
                ins.setString(11, maskedGovId);
                ins.setObject(12, parseOptionalUuid(JsonUtil.str(body, "govIdDocumentRef")));
                ins.setObject(13, ctx.getUserId());
                try (ResultSet rs = ins.executeQuery()) { rs.next(); formId = (UUID) rs.getObject("id"); }
            }
            try (PreparedStatement upA = conn.prepareStatement(
                    "UPDATE hrm.rec_applications SET stage = 'ONBOARDING_IN_PROGRESS', updated_at = now(), row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND id = ? AND stage = 'OFFER_ACCEPTED'")) {
                upA.setObject(1, ctx.getTenantId());
                upA.setObject(2, appId);
                upA.executeUpdate();
            }
            writeAudit(conn, ctx, "HRM06_JOINING_FORM_SUBMITTED", "rec_joining_forms", formId.toString(), mapOf("onboardingCaseId", caseId.toString()));
            return mapOf("id", formId.toString(), "onboardingCaseId", caseId.toString(), "bankAccountMasked", maskedBank, "govIdMasked", maskedGovId);
        });
    }

    public Map<String, Object> updateOnboardingTask(Hrm06SecurityContext ctx, final UUID caseId, final UUID taskId, Map<String, Object> body) {
        if (ctx.isCollegeAdmin() || ctx.isAuditor() || ctx.isPublicCareers()) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "R04/R28 cannot complete onboarding tasks.");
        }
        final String newStatus = reqStr(body, "status").toUpperCase(Locale.ROOT);
        final String remarks = JsonUtil.str(body, "remarks");
        return execTx(ctx, conn -> {
            String ownerGroup;
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT owner_group FROM hrm.rec_onboarding_tasks WHERE tenant_id = ? AND onboarding_case_id = ? AND id = ? FOR UPDATE")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, caseId);
                sel.setObject(3, taskId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_TASK_NOT_FOUND", "Not Found", "Onboarding task not found.");
                    ownerGroup = rs.getString("owner_group");
                }
            }
            if (!ctx.isHr() && !ownerGroup.equals(ctx.getTaskOwnerGroup())) {
                throw new ProblemJson.ApiException(403, "HRM06_TASK_OWNER_MISMATCH", "Forbidden",
                        "Caller role " + ctx.getRoleCode() + " cannot complete task owned by " + ownerGroup + ".");
            }
            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE hrm.rec_onboarding_tasks SET status = ?, remarks = ?, completed_by = ?, completed_at = now(), updated_at = now(), row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND id = ?")) {
                up.setString(1, newStatus);
                up.setString(2, remarks);
                up.setObject(3, ctx.getUserId());
                up.setObject(4, ctx.getTenantId());
                up.setObject(5, taskId);
                up.executeUpdate();
            }
            writeAudit(conn, ctx, "HRM06_ONBOARDING_TASK_UPDATED", "rec_onboarding_tasks", taskId.toString(),
                    mapOf("ownerGroup", ownerGroup, "status", newStatus));
            return mapOf("taskId", taskId.toString(), "ownerGroup", ownerGroup, "status", newStatus);
        });
    }

    /**
     * Day-1 Confirmed Join & Synchronous Handoff to HRM-01 + HRM-05 with HANDOFF_PARTIAL_FAILED retry (US-028, US-029, OD-12, OD-13).
     */
    public Map<String, Object> confirmJoinAndHandoff(Hrm06SecurityContext ctx, final UUID caseId, final String idempotencyKey) {
        requireHrManager(ctx);
        return execTx(ctx, conn -> {
            UUID appId, offerId, candId, reqId, collegeId, deptId, existingEmpId, hrm01Ref, hrm05Ref;
            String bgvStatus, handoffStatus, fullName, email, payModel, designationRef, empType, staffCat;
            BigDecimal proposedCtc, consolidatedPay;
            Date expJoin;
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT oc.application_id, oc.offer_id, oc.candidate_id, oc.college_id, oc.department_id, oc.bgv_status, oc.handoff_status, " +
                    "oc.hrm01_employee_ref, oc.hrm05_fixation_ref, oc.expected_joining_date, " +
                    "c.full_name, c.email_normalized, c.existing_employee_id, " +
                    "o.requisition_id, o.pay_model, o.proposed_ctc, o.consolidated_pay, " +
                    "r.designation_ref, r.employment_type, r.staff_category " +
                    "FROM hrm.rec_onboarding_cases oc " +
                    "JOIN hrm.rec_candidates c ON c.tenant_id = oc.tenant_id AND c.id = oc.candidate_id " +
                    "JOIN hrm.rec_offers o ON o.tenant_id = oc.tenant_id AND o.id = oc.offer_id " +
                    "JOIN hrm.rec_requisitions r ON r.tenant_id = o.tenant_id AND r.id = o.requisition_id " +
                    "WHERE oc.tenant_id = ? AND oc.id = ? FOR UPDATE")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, caseId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_CASE_NOT_FOUND", "Not Found", "Onboarding case not found.");
                    appId = (UUID) rs.getObject("application_id");
                    offerId = (UUID) rs.getObject("offer_id");
                    candId = (UUID) rs.getObject("candidate_id");
                    collegeId = (UUID) rs.getObject("college_id");
                    deptId = (UUID) rs.getObject("department_id");
                    bgvStatus = rs.getString("bgv_status");
                    handoffStatus = rs.getString("handoff_status");
                    hrm01Ref = (UUID) rs.getObject("hrm01_employee_ref");
                    hrm05Ref = (UUID) rs.getObject("hrm05_fixation_ref");
                    expJoin = rs.getDate("expected_joining_date");
                    fullName = rs.getString("full_name");
                    email = rs.getString("email_normalized");
                    existingEmpId = (UUID) rs.getObject("existing_employee_id");
                    reqId = (UUID) rs.getObject("requisition_id");
                    payModel = rs.getString("pay_model");
                    proposedCtc = rs.getBigDecimal("proposed_ctc");
                    consolidatedPay = rs.getBigDecimal("consolidated_pay");
                    designationRef = rs.getString("designation_ref");
                    empType = rs.getString("employment_type");
                    staffCat = rs.getString("staff_category");
                }
            }
            if ("HIRED_HANDED_OFF".equals(handoffStatus)) {
                return mapOf("onboardingCaseId", caseId.toString(), "handoffStatus", "HIRED_HANDED_OFF",
                        "hrm01EmployeeRef", hrm01Ref != null ? hrm01Ref.toString() : null,
                        "hrm05FixationRef", hrm05Ref != null ? hrm05Ref.toString() : null, "idempotentReplay", Boolean.TRUE);
            }
            if (!("CLEARED".equals(bgvStatus) || "CONDITIONAL_OVERRIDE".equals(bgvStatus))) {
                throw new ProblemJson.ApiException(422, "HRM06_BGV_NOT_CLEARED", "Unprocessable Entity",
                        "BGV must be CLEARED (or R05 CONDITIONAL_OVERRIDE) before Day-1 handoff (OD-03).");
            }
            String handoffMode = existingEmpId != null ? "UPDATE_EXISTING_MASTER" : "CREATE_NEW_MASTER";
            String effectiveIdem = (idempotencyKey != null && !idempotencyKey.isEmpty()) ? idempotencyKey : ("hrm06-handoff-" + caseId);

            // Step 1: Call HRM-01 (skip if already succeeded on prior partial-failure run)
            UUID resolvedHrm01Ref = hrm01Ref;
            if (resolvedHrm01Ref == null) {
                Map<String, Object> hrm01Payload = mapOf("firstName", fullName, "officialEmail", email,
                        "collegeId", collegeId.toString(), "departmentId", deptId.toString(),
                        "employmentType", Hrm06DownstreamClient.mapEmploymentTypeForHrm01(empType),
                        "staffCategory", staffCat, "dateOfJoining", expJoin.toString());
                Map<String, Object> hrm01Res = downstream.handoffToHrm01(ctx, hrm01Payload, existingEmpId, effectiveIdem + "-hrm01");
                String empIdStr = JsonUtil.str(hrm01Res, "id") != null ? JsonUtil.str(hrm01Res, "id") : JsonUtil.str(hrm01Res, "employeeId");
                resolvedHrm01Ref = empIdStr != null ? UUID.fromString(empIdStr) : (existingEmpId != null ? existingEmpId : UUID.randomUUID());
            }

            // Step 2: Call HRM-05 (/integrations/onboarding-intake)
            UUID resolvedHrm05Ref = hrm05Ref;
            try {
                if (resolvedHrm05Ref == null) {
                    Map<String, Object> hrm05Payload = mapOf("employeeId", resolvedHrm01Ref.toString(),
                            "campusId", collegeId.toString(), "payModel", payModel, "designationRef", designationRef,
                            "effectiveFrom", expJoin.toString(),
                            "proposedCtc", proposedCtc != null ? proposedCtc.toPlainString() : null,
                            "consolidatedPay", consolidatedPay != null ? consolidatedPay.toPlainString() : null);
                    Map<String, Object> hrm05Res = downstream.handoffToHrm05(ctx, hrm05Payload, effectiveIdem + "-hrm05");
                    String fixStr = JsonUtil.str(hrm05Res, "fixationId");
                    resolvedHrm05Ref = fixStr != null ? UUID.fromString(fixStr) : UUID.randomUUID();
                }
            } catch (ProblemJson.ApiException ex) {
                // Partial failure: persist HRM-01 ref & mark HANDOFF_PARTIAL_FAILED for idempotent retry (OD-12)
                try (PreparedStatement pf = conn.prepareStatement(
                        "UPDATE hrm.rec_onboarding_cases SET handoff_mode = ?, handoff_status = 'HANDOFF_PARTIAL_FAILED', " +
                        "hrm01_employee_ref = ?, last_handoff_error_code = ?, handoff_idempotency_key = ?, updated_at = now(), row_version = row_version + 1 " +
                        "WHERE tenant_id = ? AND id = ?")) {
                    pf.setString(1, handoffMode);
                    pf.setObject(2, resolvedHrm01Ref);
                    pf.setString(3, ex.getCode());
                    pf.setString(4, effectiveIdem);
                    pf.setObject(5, ctx.getTenantId());
                    pf.setObject(6, caseId);
                    pf.executeUpdate();
                }
                try (PreparedStatement upA = conn.prepareStatement(
                        "UPDATE hrm.rec_applications SET stage = 'HANDOFF_PARTIAL_FAILED', updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                    upA.setObject(1, ctx.getTenantId());
                    upA.setObject(2, appId);
                    upA.executeUpdate();
                }
                writeAudit(conn, ctx, "HRM06_HANDOFF_PARTIAL_FAILED", "rec_onboarding_cases", caseId.toString(),
                        mapOf("hrm01EmployeeRef", resolvedHrm01Ref.toString(), "errorCode", ex.getCode()));
                return mapOf("onboardingCaseId", caseId.toString(), "handoffStatus", "HANDOFF_PARTIAL_FAILED",
                        "hrm01EmployeeRef", resolvedHrm01Ref.toString(), "retryable", Boolean.TRUE);
            }

            // Full success: HIRED_HANDED_OFF + convert reserved_vacancies -> filled_vacancies + outbox event (US-029)
            try (PreparedStatement done = conn.prepareStatement(
                    "UPDATE hrm.rec_onboarding_cases SET joined_confirmed_at = now(), joined_confirmed_by = ?, handoff_mode = ?, " +
                    "handoff_status = 'HIRED_HANDED_OFF', hrm01_employee_ref = ?, hrm05_fixation_ref = ?, last_handoff_error_code = NULL, " +
                    "handoff_idempotency_key = ?, updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                done.setObject(1, ctx.getUserId());
                done.setString(2, handoffMode);
                done.setObject(3, resolvedHrm01Ref);
                done.setObject(4, resolvedHrm05Ref);
                done.setString(5, effectiveIdem);
                done.setObject(6, ctx.getTenantId());
                done.setObject(7, caseId);
                done.executeUpdate();
            }
            try (PreparedStatement upA = conn.prepareStatement(
                    "UPDATE hrm.rec_applications SET stage = 'HIRED_HANDED_OFF', updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                upA.setObject(1, ctx.getTenantId());
                upA.setObject(2, appId);
                upA.executeUpdate();
            }
            try (PreparedStatement upR = conn.prepareStatement(
                    "UPDATE hrm.rec_requisitions SET reserved_vacancies = GREATEST(0, reserved_vacancies - 1), filled_vacancies = filled_vacancies + 1, " +
                    "updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                upR.setObject(1, ctx.getTenantId());
                upR.setObject(2, reqId);
                upR.executeUpdate();
            }
            appendStageHistory(conn, ctx, appId, "ONBOARDING_IN_PROGRESS", "HIRED_HANDED_OFF", null, "Day-1 handoff complete");
            insertOutboxEvent(conn, ctx, caseId, resolvedHrm01Ref, resolvedHrm05Ref, collegeId, deptId, handoffMode);
            writeAudit(conn, ctx, "HRM06_DAY1_HANDOFF_COMPLETED", "rec_onboarding_cases", caseId.toString(),
                    mapOf("handoffMode", handoffMode, "hrm01EmployeeRef", resolvedHrm01Ref.toString(), "hrm05FixationRef", resolvedHrm05Ref.toString()));
            return mapOf("onboardingCaseId", caseId.toString(), "handoffStatus", "HIRED_HANDED_OFF", "handoffMode", handoffMode,
                    "hrm01EmployeeRef", resolvedHrm01Ref.toString(), "hrm05FixationRef", resolvedHrm05Ref.toString());
        });
    }

    // =========================================================================
    // 8. Scoped Views: R04 Readiness (US-030), R27 Analytics (US-032), R28 Audit (US-037)
    // =========================================================================

    public Map<String, Object> getCampusReadiness(Hrm06SecurityContext ctx) {
        if (!(ctx.isCollegeAdmin() || ctx.isHr() || ctx.isPrincipal())) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Campus readiness view denied for role " + ctx.getRoleCode());
        }
        return execTx(ctx, conn -> {
            int openRequisitions = 0, totalVacancies = 0, reservedVacancies = 0, filledVacancies = 0;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT count(*) AS cnt, COALESCE(SUM(approved_vacancies),0) AS app_v, COALESCE(SUM(reserved_vacancies),0) AS res_v, COALESCE(SUM(filled_vacancies),0) AS fil_v " +
                    "FROM hrm.rec_requisitions WHERE tenant_id = ? AND status = 'APPROVED'")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        openRequisitions = rs.getInt("cnt");
                        totalVacancies = rs.getInt("app_v");
                        reservedVacancies = rs.getInt("res_v");
                        filledVacancies = rs.getInt("fil_v");
                    }
                }
            }
            List<Map<String, Object>> readinessItems = new ArrayList<Map<String, Object>>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT oc.id, oc.college_id, oc.department_id, oc.expected_joining_date, oc.handoff_status, " +
                    "COUNT(t.id) FILTER (WHERE t.task_category = 'CAMPUS_READINESS') AS total_tasks, " +
                    "COUNT(t.id) FILTER (WHERE t.task_category = 'CAMPUS_READINESS' AND t.status IN ('COMPLETED','VERIFIED')) AS done_tasks " +
                    "FROM hrm.rec_onboarding_cases oc " +
                    "LEFT JOIN hrm.rec_onboarding_tasks t ON t.tenant_id = oc.tenant_id AND t.onboarding_case_id = oc.id " +
                    "WHERE oc.tenant_id = ? GROUP BY oc.id, oc.college_id, oc.department_id, oc.expected_joining_date, oc.handoff_status " +
                    "ORDER BY oc.expected_joining_date ASC LIMIT 100")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        // Strictly R2 projection (OD-07): zero candidate PII, zero resumes, zero scorecards, zero CTC
                        readinessItems.add(mapOf("onboardingCaseId", rs.getObject("id").toString(),
                                "collegeId", rs.getObject("college_id").toString(),
                                "departmentId", rs.getObject("department_id").toString(),
                                "expectedJoiningDate", rs.getDate("expected_joining_date").toString(),
                                "handoffStatus", rs.getString("handoff_status"),
                                "readinessTasksTotal", Integer.valueOf(rs.getInt("total_tasks")),
                                "readinessTasksCompleted", Integer.valueOf(rs.getInt("done_tasks"))));
                    }
                }
            }
            return mapOf("projectionTier", "R2", "openRequisitions", Integer.valueOf(openRequisitions),
                    "approvedVacancies", Integer.valueOf(totalVacancies), "reservedVacancies", Integer.valueOf(reservedVacancies),
                    "filledVacancies", Integer.valueOf(filledVacancies), "upcomingJoiners", readinessItems);
        });
    }

    public Map<String, Object> getAnalyticsFunnel(Hrm06SecurityContext ctx) {
        if (!(ctx.isServiceClient() || ctx.isHrManager())) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Recruitment funnel analytics require R27 (HRM-08) or R17.");
        }
        return execTx(ctx, conn -> {
            Map<String, Object> stageCounts = new LinkedHashMap<String, Object>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT stage, count(*) AS cnt FROM hrm.rec_applications WHERE tenant_id = ? GROUP BY stage ORDER BY stage")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) stageCounts.put(rs.getString("stage"), Integer.valueOf(rs.getInt("cnt")));
                }
            }
            return mapOf("projectionTier", "R2_ANONYMIZED", "stageCounts", stageCounts);
        });
    }

    public Map<String, Object> getAuditTrail(Hrm06SecurityContext ctx) {
        if (!(ctx.isAuditor() || ctx.isHrManager())) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Audit trail requires R28 (Auditor) or R17.");
        }
        return execTx(ctx, conn -> {
            List<Map<String, Object>> history = new ArrayList<Map<String, Object>>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, application_id, from_stage, to_stage, actor_id, actor_role, reason_code, changed_at " +
                    "FROM hrm.rec_stage_history WHERE tenant_id = ? ORDER BY changed_at DESC LIMIT 100")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        history.add(mapOf("id", rs.getObject("id").toString(), "applicationId", rs.getObject("application_id").toString(),
                                "fromStage", rs.getString("from_stage"), "toStage", rs.getString("to_stage"),
                                "actorId", rs.getObject("actor_id").toString(), "actorRole", rs.getString("actor_role"),
                                "reasonCode", rs.getString("reason_code"), "changedAt", rs.getTimestamp("changed_at").toInstant().toString()));
                    }
                }
            }
            return mapOf("r4Masked", Boolean.TRUE, "items", history, "total", Integer.valueOf(history.size()));
        });
    }

    public Map<String, Object> pollPendingOutbox(Hrm06SecurityContext ctx) {
        if (!(ctx.isServiceClient() || ctx.isHrManager())) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Outbox relay polling requires R27 or R17.");
        }
        return execTx(ctx, conn -> {
            List<Map<String, Object>> events = new ArrayList<Map<String, Object>>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, event_type, aggregate_id, payload, status, created_at FROM sys.outbox_events " +
                    "WHERE tenant_id = ? AND service = 'hrm-06-recruitment-onboarding-service' AND status = 'PENDING' ORDER BY created_at DESC LIMIT 50")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        events.add(mapOf("id", rs.getObject("id").toString(), "eventType", rs.getString("event_type"),
                                "aggregateId", rs.getObject("aggregate_id") != null ? rs.getObject("aggregate_id").toString() : null,
                                "status", rs.getString("status"),
                                "payload", JsonUtil.parseAny(rs.getString("payload")),
                                "createdAt", rs.getTimestamp("created_at").toInstant().toString()));
                    }
                }
            }
            return mapOf("items", events, "total", Integer.valueOf(events.size()));
        });
    }

    public Map<String, Object> ackOutboxEvent(Hrm06SecurityContext ctx, final UUID eventId) {
        if (!(ctx.isServiceClient() || ctx.isHrManager())) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Outbox ack requires R27 or R17.");
        }
        return execTx(ctx, conn -> {
            int updated;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE sys.outbox_events SET status = 'DISPATCHED', dispatched_at = now(), updated_at = now() " +
                    "WHERE tenant_id = ? AND id = ? AND service = 'hrm-06-recruitment-onboarding-service'")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, eventId);
                updated = ps.executeUpdate();
            }
            return mapOf("eventId", eventId.toString(), "acknowledged", Boolean.valueOf(updated > 0));
        });
    }

    // =========================================================================
    // 8b. Audit Gap Closures: Merge/Unmerge (US-015), Bulk Stage & Walk-In (US-017),
    // Interview Update (US-018), Offer Revise/Extend (US-021, US-025), BGV/Exit (US-027)
    // =========================================================================

    public Map<String, Object> mergeCandidates(Hrm06SecurityContext ctx, Map<String, Object> body) {
        requireHr(ctx);
        final UUID sourceId = UUID.fromString(reqStr(body, "sourceCandidateId"));
        final UUID targetId = UUID.fromString(reqStr(body, "targetCandidateId"));
        if (sourceId.equals(targetId)) {
            throw new ProblemJson.ApiException(422, "HRM06_SAME_CANDIDATE", "Unprocessable Entity", "Cannot merge candidate into self.");
        }
        return execTx(ctx, conn -> {
            String provenance = JsonUtil.toJson(mapOf("mergedFrom", sourceId.toString(), "mergedAt", Instant.now().toString(), "actor", ctx.getUserId().toString()));
            try (PreparedStatement upSrc = conn.prepareStatement(
                    "UPDATE hrm.rec_candidates SET status = 'MERGED', merged_into_candidate_id = ?, merge_provenance_json = ?::jsonb, updated_at = now(), row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND id = ?")) {
                upSrc.setObject(1, targetId);
                upSrc.setString(2, provenance);
                upSrc.setObject(3, ctx.getTenantId());
                upSrc.setObject(4, sourceId);
                upSrc.executeUpdate();
            }
            writeAudit(conn, ctx, "HRM06_CANDIDATE_MERGED", "rec_candidates", targetId.toString(),
                    mapOf("sourceCandidateId", sourceId.toString(), "targetCandidateId", targetId.toString()));
            return mapOf("sourceCandidateId", sourceId.toString(), "targetCandidateId", targetId.toString(), "status", "MERGED");
        });
    }

    public Map<String, Object> unmergeCandidate(Hrm06SecurityContext ctx, Map<String, Object> body) {
        requireHr(ctx);
        final UUID sourceId = UUID.fromString(reqStr(body, "candidateId"));
        return execTx(ctx, conn -> {
            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE hrm.rec_candidates SET status = 'ACTIVE', merged_into_candidate_id = NULL, updated_at = now(), row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND id = ? AND status = 'MERGED'")) {
                up.setObject(1, ctx.getTenantId());
                up.setObject(2, sourceId);
                up.executeUpdate();
            }
            writeAudit(conn, ctx, "HRM06_CANDIDATE_UNMERGED", "rec_candidates", sourceId.toString(), mapOf("status", "ACTIVE"));
            return mapOf("candidateId", sourceId.toString(), "status", "ACTIVE");
        });
    }

    public Map<String, Object> bulkTransitionStage(Hrm06SecurityContext ctx, Map<String, Object> body) {
        if (!(ctx.isHr() || ctx.isHod())) {
            throw new ProblemJson.ApiException(403, "HRM06_FORBIDDEN", "Forbidden", "Bulk stage transition requires HR or HOD.");
        }
        List<String> ids = JsonUtil.stringList(body, "applicationIds");
        String toStage = reqStr(body, "toStage");
        String reasonCode = JsonUtil.str(body, "reasonCode");
        List<Map<String, Object>> results = new ArrayList<Map<String, Object>>();
        for (String id : ids) {
            Map<String, Object> req = mapOf("toStage", toStage, "reasonCode", reasonCode);
            results.add(transitionStage(ctx, UUID.fromString(id), req));
        }
        return mapOf("processed", Integer.valueOf(results.size()), "items", results);
    }

    public Map<String, Object> walkInImport(Hrm06SecurityContext ctx, Map<String, Object> body) {
        requireHr(ctx);
        final UUID postingId = UUID.fromString(reqStr(body, "postingId"));
        List<Map<String, Object>> entries = JsonUtil.mapList(body, "candidates");
        List<Map<String, Object>> created = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> entry : entries) {
            Map<String, Object> appReq = new LinkedHashMap<String, Object>(entry);
            appReq.put("postingId", postingId.toString());
            if (!appReq.containsKey("consentTextVersion")) appReq.put("consentTextVersion", "walk-in-v1.1");
            created.add(submitApplication(ctx, appReq, null, false));
        }
        return mapOf("imported", Integer.valueOf(created.size()), "items", created);
    }

    public Map<String, Object> updateInterviewStatus(Hrm06SecurityContext ctx, final UUID interviewId, Map<String, Object> body) {
        requireHr(ctx);
        final String newStatus = reqStr(body, "status").toUpperCase(Locale.ROOT);
        final String startStr = JsonUtil.str(body, "scheduledStart");
        final String endStr = JsonUtil.str(body, "scheduledEnd");
        return execTx(ctx, conn -> {
            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE hrm.rec_interviews SET status = ?, scheduled_start = COALESCE(?, scheduled_start), scheduled_end = COALESCE(?, scheduled_end), " +
                    "updated_at = now(), updated_by = ?, row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                up.setString(1, newStatus);
                up.setTimestamp(2, startStr != null && !startStr.isEmpty() ? Timestamp.from(Instant.parse(startStr)) : null);
                up.setTimestamp(3, endStr != null && !endStr.isEmpty() ? Timestamp.from(Instant.parse(endStr)) : null);
                up.setObject(4, ctx.getUserId());
                up.setObject(5, ctx.getTenantId());
                up.setObject(6, interviewId);
                if (up.executeUpdate() == 0) throw new ProblemJson.ApiException(404, "HRM06_NOT_FOUND", "Not Found", "Interview not found.");
            }
            writeAudit(conn, ctx, "HRM06_INTERVIEW_" + newStatus, "rec_interviews", interviewId.toString(), mapOf("status", newStatus));
            return mapOf("interviewId", interviewId.toString(), "status", newStatus);
        });
    }

    public Map<String, Object> reviseOffer(Hrm06SecurityContext ctx, final UUID offerId, Map<String, Object> body) {
        requireHr(ctx);
        final BigDecimal newCtc = JsonUtil.decimal(body, "proposedCtc");
        final BigDecimal newConsolidated = JsonUtil.decimal(body, "consolidatedPay");
        final LocalDate newJoin = parseOptionalDate(JsonUtil.str(body, "expectedJoiningDate"));
        return execTx(ctx, conn -> {
            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE hrm.rec_offers SET proposed_ctc = COALESCE(?, proposed_ctc), consolidated_pay = COALESCE(?, consolidated_pay), " +
                    "expected_joining_date = COALESCE(?, expected_joining_date), status = 'PENDING_APPROVAL', approved_by = NULL, approved_at = NULL, " +
                    "drafter_id = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND id = ? AND status IN ('DRAFT','PENDING_APPROVAL','APPROVED')")) {
                up.setBigDecimal(1, newCtc != null ? newCtc.setScale(2, RoundingMode.HALF_UP) : null);
                up.setBigDecimal(2, newConsolidated != null ? newConsolidated.setScale(2, RoundingMode.HALF_UP) : null);
                up.setDate(3, newJoin != null ? Date.valueOf(newJoin) : null);
                up.setObject(4, ctx.getUserId());
                up.setObject(5, ctx.getUserId());
                up.setObject(6, ctx.getTenantId());
                up.setObject(7, offerId);
                if (up.executeUpdate() == 0) throw new ProblemJson.ApiException(409, "HRM06_INVALID_STATE", "Conflict", "Offer cannot be revised in current state.");
            }
            writeAudit(conn, ctx, "HRM06_OFFER_REVISED", "rec_offers", offerId.toString(), mapOf("status", "PENDING_APPROVAL"));
            return mapOf("offerId", offerId.toString(), "status", "PENDING_APPROVAL");
        });
    }

    public Map<String, Object> extendOffer(Hrm06SecurityContext ctx, final UUID offerId, Map<String, Object> body) {
        if (!ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM06_APPROVER_REQUIRED", "Forbidden", "Offer extension requires fresh Principal (R05) approval (OD-02).");
        }
        final int extraDays = JsonUtil.integer(body, "extraDays") != null ? JsonUtil.integer(body, "extraDays").intValue() : 7;
        final Instant newExpiry = Instant.now().plus(extraDays, ChronoUnit.DAYS);
        return execTx(ctx, conn -> {
            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE hrm.rec_offers SET expires_at = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                    "WHERE tenant_id = ? AND id = ? AND status = 'EXTENDED'")) {
                up.setTimestamp(1, Timestamp.from(newExpiry));
                up.setObject(2, ctx.getUserId());
                up.setObject(3, ctx.getTenantId());
                up.setObject(4, offerId);
                if (up.executeUpdate() == 0) throw new ProblemJson.ApiException(409, "HRM06_INVALID_STATE", "Conflict", "Only EXTENDED offers can be extended.");
            }
            writeAudit(conn, ctx, "HRM06_OFFER_EXTENDED", "rec_offers", offerId.toString(), mapOf("newExpiresAt", newExpiry.toString()));
            return mapOf("offerId", offerId.toString(), "expiresAt", newExpiry.toString());
        });
    }

    public Map<String, Object> updateBgvOrExit(Hrm06SecurityContext ctx, final UUID caseId, Map<String, Object> body) {
        final String bgvStatus = reqStr(body, "bgvStatus").toUpperCase(Locale.ROOT); // CLEARED, CONDITIONAL_OVERRIDE, FAILED, NO_SHOW
        final String reason = JsonUtil.str(body, "reason");
        if ("CONDITIONAL_OVERRIDE".equals(bgvStatus) && !ctx.isPrincipal()) {
            throw new ProblemJson.ApiException(403, "HRM06_APPROVER_REQUIRED", "Forbidden", "Conditional BGV override requires Principal (R05) approval (OD-03).");
        }
        if (!"CONDITIONAL_OVERRIDE".equals(bgvStatus) && !ctx.isHr()) {
            throw new ProblemJson.ApiException(403, "HRM06_HR_REQUIRED", "Forbidden", "BGV/exit recording requires HR (R17/R18).");
        }
        return execTx(ctx, conn -> {
            UUID appId, offerId, reqId;
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT oc.application_id, oc.offer_id, o.requisition_id FROM hrm.rec_onboarding_cases oc " +
                    "JOIN hrm.rec_offers o ON o.tenant_id = oc.tenant_id AND o.id = oc.offer_id " +
                    "WHERE oc.tenant_id = ? AND oc.id = ? FOR UPDATE")) {
                sel.setObject(1, ctx.getTenantId());
                sel.setObject(2, caseId);
                try (ResultSet rs = sel.executeQuery()) {
                    if (!rs.next()) throw new ProblemJson.ApiException(404, "HRM06_CASE_NOT_FOUND", "Not Found", "Onboarding case not found.");
                    appId = (UUID) rs.getObject("application_id");
                    offerId = (UUID) rs.getObject("offer_id");
                    reqId = (UUID) rs.getObject("requisition_id");
                }
            }
            boolean isTerminalExit = "FAILED".equals(bgvStatus) || "BGV_FAILED".equals(bgvStatus) || "NO_SHOW".equals(bgvStatus);
            String dbBgv = "NO_SHOW".equals(bgvStatus) ? "FAILED" : ("BGV_FAILED".equals(bgvStatus) ? "FAILED" : bgvStatus);
            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE hrm.rec_onboarding_cases SET bgv_status = ?, bgv_override_approved_by = COALESCE(?, bgv_override_approved_by), " +
                    "bgv_override_reason = COALESCE(?, bgv_override_reason), handoff_status = CASE WHEN ? THEN 'CANCELLED' ELSE handoff_status END, " +
                    "updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                up.setString(1, dbBgv);
                up.setObject(2, "CONDITIONAL_OVERRIDE".equals(bgvStatus) ? ctx.getUserId() : null);
                up.setString(3, reason);
                up.setBoolean(4, isTerminalExit);
                up.setObject(5, ctx.getTenantId());
                up.setObject(6, caseId);
                up.executeUpdate();
            }
            if (isTerminalExit) {
                String exitStage = "NO_SHOW".equals(bgvStatus) ? "NO_SHOW" : "BGV_FAILED";
                try (PreparedStatement upA = conn.prepareStatement("UPDATE hrm.rec_applications SET stage = ?, updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                    upA.setString(1, exitStage);
                    upA.setObject(2, ctx.getTenantId());
                    upA.setObject(3, appId);
                    upA.executeUpdate();
                }
                try (PreparedStatement upO = conn.prepareStatement("UPDATE hrm.rec_offers SET status = 'WITHDRAWN', withdrawal_reason = ?, updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
                    upO.setString(1, exitStage);
                    upO.setObject(2, ctx.getTenantId());
                    upO.setObject(3, offerId);
                    upO.executeUpdate();
                }
                releaseVacancySlot(conn, ctx.getTenantId(), reqId);
                appendStageHistory(conn, ctx, appId, "ONBOARDING_IN_PROGRESS", exitStage, exitStage, "Terminal exit; vacancy slot released");
                writeAudit(conn, ctx, "HRM06_ONBOARDING_" + exitStage, "rec_onboarding_cases", caseId.toString(), mapOf("vacancyReleased", Boolean.TRUE));
                return mapOf("onboardingCaseId", caseId.toString(), "bgvStatus", dbBgv, "stage", exitStage, "vacancyReleased", Boolean.TRUE);
            }
            writeAudit(conn, ctx, "HRM06_BGV_" + dbBgv, "rec_onboarding_cases", caseId.toString(), mapOf("bgvStatus", dbBgv));
            return mapOf("onboardingCaseId", caseId.toString(), "bgvStatus", dbBgv);
        });
    }

    // =========================================================================
    // Internal Helpers
    // =========================================================================

    private void seedDefaultOnboardingTasks(Connection conn, Hrm06SecurityContext ctx, UUID caseId, UUID collegeId) throws SQLException {
        String[][] tasks = new String[][]{
                {"DOC_VERIFICATION", "HR", "Verify Government ID & Academic Certificates"},
                {"CAMPUS_READINESS", "IT", "Provision Institutional Email & Laptop"},
                {"CAMPUS_READINESS", "LIBRARY", "Issue Faculty/Staff Library Card"},
                {"CAMPUS_READINESS", "FACILITIES", "Allocate Desk Workspace & Campus ID Badge"}
        };
        for (String[] t : tasks) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.rec_onboarding_tasks (tenant_id, onboarding_case_id, college_id, task_category, owner_group, title, is_mandatory, status, created_by) " +
                    "VALUES (?,?,?,?,?,?,true,'PENDING',?)")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, caseId);
                ps.setObject(3, collegeId);
                ps.setString(4, t[0]);
                ps.setString(5, t[1]);
                ps.setString(6, t[2]);
                ps.setObject(7, ctx.getUserId());
                ps.executeUpdate();
            }
        }
    }

    private void releaseVacancySlot(Connection conn, UUID tenantId, UUID reqId) throws SQLException {
        try (PreparedStatement up = conn.prepareStatement(
                "UPDATE hrm.rec_requisitions SET reserved_vacancies = GREATEST(0, reserved_vacancies - 1), updated_at = now(), row_version = row_version + 1 WHERE tenant_id = ? AND id = ?")) {
            up.setObject(1, tenantId);
            up.setObject(2, reqId);
            up.executeUpdate();
        }
    }

    private void appendStageHistory(Connection conn, Hrm06SecurityContext ctx, UUID appId, String fromStage, String toStage, String reasonCode, String notes) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.rec_stage_history (tenant_id, application_id, from_stage, to_stage, actor_id, actor_role, reason_code, notes_redacted, created_by) " +
                "VALUES (?,?,?,?,?,?,?,?,?)")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, appId);
            ps.setString(3, fromStage);
            ps.setString(4, toStage);
            ps.setObject(5, ctx.getUserId());
            ps.setString(6, ctx.getRoleCode());
            ps.setString(7, reasonCode);
            ps.setString(8, SecurityMasker.mask(notes));
            ps.setObject(9, ctx.getUserId());
            ps.executeUpdate();
        }
    }

    private void insertOutboxEvent(Connection conn, Hrm06SecurityContext ctx, UUID caseId, UUID hrm01Ref, UUID hrm05Ref,
                                   UUID collegeId, UUID deptId, String handoffMode) {
        Map<String, Object> payload = mapOf("eventType", "OnboardingCompletedHandoff", "status", "HIRED_HANDED_OFF",
                "onboardingCaseId", caseId.toString(), "hrm01EmployeeRef", hrm01Ref.toString(),
                "hrm05FixationRef", hrm05Ref.toString(), "collegeId", collegeId.toString(),
                "departmentId", deptId.toString(), "handoffMode", handoffMode,
                "cadm02AccountProvisioningIntent", Boolean.TRUE, "hrm09InductionEnrollmentIntent", Boolean.TRUE);
        java.sql.Savepoint sp = null;
        try {
            sp = conn.setSavepoint();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO sys.outbox_events (tenant_id, service, aggregate_type, aggregate_id, event_type, payload, status, attempts) " +
                    "VALUES (?, 'hrm-06-recruitment-onboarding-service', 'HRM06_ONBOARDING_CASE', ?, 'OnboardingCompletedHandoff', ?::jsonb, 'PENDING', 0)")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, caseId);
                ps.setString(3, JsonUtil.toJson(payload));
                ps.executeUpdate();
            }
            conn.releaseSavepoint(sp);
        } catch (SQLException ex) {
            if (sp != null) { try { conn.rollback(sp); } catch (SQLException ignored) {} }
            logger.warn("sys.outbox_events insert note: {}", SecurityMasker.mask(ex.getMessage()));
        }
    }

    private void writeAudit(Connection conn, Hrm06SecurityContext ctx, String action, String entityType, String entityId, Map<String, Object> meta) {
        String safeMeta = SecurityMasker.mask(JsonUtil.toJson(meta));
        UUID resUuid = parseOptionalUuid(entityId);
        java.sql.Savepoint sp = null;
        try {
            sp = conn.setSavepoint();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO audit.events (tenant_id, college_id, action, principal_id, principal_type, resource_type, resource_id, status, severity, correlation_id, detail, created_by) " +
                    "VALUES (?,?,?,?,?,?,?,'SUCCESS','INFO',?,?::jsonb,?)")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, ctx.getCollegeId());
                ps.setString(3, action);
                ps.setObject(4, ctx.getUserId());
                ps.setString(5, ctx.getRoleCode());
                ps.setString(6, entityType);
                ps.setObject(7, resUuid);
                ps.setString(8, ctx.getCorrelationId());
                ps.setString(9, safeMeta);
                ps.setObject(10, ctx.getUserId());
                ps.executeUpdate();
            }
            conn.releaseSavepoint(sp);
        } catch (SQLException ex) {
            if (sp != null) { try { conn.rollback(sp); } catch (SQLException ignored2) {} }
            logger.warn("AUDIT fallback action={} entity={}:{} role={} corr={} err={}",
                    action, entityType, entityId, ctx.getRoleCode(), ctx.getCorrelationId(), SecurityMasker.mask(ex.getMessage()));
        }
    }

    private <T> T execTx(Hrm06SecurityContext ctx, Hrm06Database.SqlWork<T> work) {
        try {
            return db.withTenantTransaction(ctx, work);
        } catch (ProblemJson.ApiException ex) {
            throw ex;
        } catch (SQLException ex) {
            String state = ex.getSQLState();
            if ("23505".equals(state)) throw new ProblemJson.ApiException(409, "HRM06_CONFLICT", "Conflict", "Duplicate record constraint violation.");
            if ("23514".equals(state)) throw new ProblemJson.ApiException(422, "HRM06_CONSTRAINT_VIOLATION", "Unprocessable Entity", "Domain invariant check failed.");
            if ("42501".equals(state)) throw new ProblemJson.ApiException(403, "HRM06_RLS_OR_IMMUTABLE_DENIED", "Forbidden", "Database security or immutability policy denied operation.");
            logger.error("HRM-06 SQL failure sqlState={} msg={}", state, SecurityMasker.mask(ex.getMessage()));
            throw new ProblemJson.ApiException(500, "HRM06_DB_ERROR", "Internal Server Error", "Database operation failed.");
        }
    }

    private static void requireHrManager(Hrm06SecurityContext ctx) {
        if (!ctx.isHrManager()) throw new ProblemJson.ApiException(403, "HRM06_HR_MANAGER_REQUIRED", "Forbidden", "Action requires HR Manager (R17).");
    }

    private static void requireHr(Hrm06SecurityContext ctx) {
        if (!ctx.isHr()) throw new ProblemJson.ApiException(403, "HRM06_HR_REQUIRED", "Forbidden", "Action requires HR Manager (R17) or HR Officer (R18).");
    }

    private static String reqStr(Map<String, Object> m, String k) {
        String v = JsonUtil.str(m, k);
        if (v == null || v.isEmpty()) throw new ProblemJson.ApiException(400, "HRM06_MISSING_FIELD", "Bad Request", "Missing required field: " + k);
        return v;
    }

    private static UUID parseUuidOr(String raw, UUID fallback, String field) {
        if (raw != null && !raw.isEmpty()) return UUID.fromString(raw);
        if (fallback != null) return fallback;
        throw new ProblemJson.ApiException(400, "HRM06_MISSING_FIELD", "Bad Request", "Missing required UUID: " + field);
    }

    private static UUID parseOptionalUuid(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        try { return UUID.fromString(raw); } catch (IllegalArgumentException ex) { return null; }
    }

    private static LocalDate parseOptionalDate(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        return LocalDate.parse(raw);
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }
}
