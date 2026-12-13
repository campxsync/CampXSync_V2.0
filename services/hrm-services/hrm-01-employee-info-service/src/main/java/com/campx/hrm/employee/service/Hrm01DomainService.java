package com.campx.hrm.employee.service;

import com.campx.hrm.employee.persistence.Hrm01Database;
import com.campx.hrm.employee.security.Hrm01SecurityContext;
import com.campx.hrm.employee.util.JsonUtil;
import com.campx.hrm.employee.util.ProblemJson;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.platform.audit.AuditRecord;
import com.campx.platform.audit.PostgresAuditRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Core domain service for HRM-01 Employee Information Service (US-001 through US-065).
 * Owns business invariants, RBAC/ABAC scope, T1-T4 projection, SoD, and PostgreSQL persistence.
 */
public class Hrm01DomainService {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Hrm01DomainService.class);
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_BATCH_SIZE = 100;

    private final Hrm01Database db;
    private final PostgresAuditRepository auditRepo;

    public Hrm01DomainService(Hrm01Database db) {
        this.db = db;
        this.auditRepo = new PostgresAuditRepository();
    }

    // =========================================================================
    // S1: Create, Read, Search, Update Employee Master
    // =========================================================================

    public Map<String, Object> createEmployee(Hrm01SecurityContext ctx, Map<String, Object> body,
                                              String idempotencyKey, String method, String path) throws SQLException {
        requireHrWriter(ctx, "Only HR Manager (R17) or HR Officer (R18) may create employee records.");

        String firstName = requireNonBlank(JsonUtil.str(body, "firstName"), "firstName");
        String lastName = JsonUtil.str(body, "lastName");
        String displayName = JsonUtil.str(body, "displayName");
        if (displayName == null || displayName.isEmpty()) {
            displayName = (firstName + (lastName != null && !lastName.isEmpty() ? " " + lastName : "")).trim();
        }
        String email = JsonUtil.str(body, "officialEmail");
        if (email == null || email.isEmpty()) email = JsonUtil.str(body, "email");
        String requestedEmpNo = JsonUtil.str(body, "employeeNo");
        String employmentType = firstNonBlank(JsonUtil.str(body, "employmentType"), "PERMANENT");
        String staffCategory = firstNonBlank(JsonUtil.str(body, "staffCategory"), "TEACHING");
        UUID collegeId = parseUuidOr(JsonUtil.str(body, "collegeId"), ctx.getCollegeId());
        if (collegeId == null) {
            throw new ProblemJson.ApiException(422, "HRM01_COLLEGE_REQUIRED", "Unprocessable Entity", "collegeId is required.");
        }
        UUID departmentId = parseOptionalUuid(JsonUtil.str(body, "departmentId"));
        UUID designationId = parseOptionalUuid(JsonUtil.str(body, "designationId"));
        String dobStr = JsonUtil.str(body, "dateOfBirth");
        String dojStr = JsonUtil.str(body, "dateOfJoining");

        final String finalDisplayName = displayName;
        final String finalEmail = email;

        return db.withTenantTransaction(ctx, conn -> {
            // 1. Idempotency check (US-024)
            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                Map<String, Object> cached = findIdempotency(conn, ctx.getTenantId(), idempotencyKey.trim(), method, path);
                if (cached != null) return cached;
            }

            // 2. Validate college & department in tenant
            ensureCollegeInTenant(conn, ctx.getTenantId(), collegeId);
            if (departmentId != null) ensureDepartmentInTenant(conn, ctx.getTenantId(), departmentId);

            // 3. Duplicate identity detection (US-023)
            if (finalEmail != null && !finalEmail.isEmpty()) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id FROM core.persons WHERE tenant_id = ? AND lower(primary_email) = lower(?) AND deleted_at IS NULL LIMIT 1")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setString(2, finalEmail);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            throw new ProblemJson.ApiException(409, "HRM01_DUPLICATE_IDENTITY", "Conflict",
                                    "An employee/person with this email already exists in the institution.");
                        }
                    }
                }
            }
            if (dobStr != null && !dobStr.isEmpty()) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id FROM core.persons WHERE tenant_id = ? AND lower(first_name) = lower(?) AND lower(coalesce(last_name,'')) = lower(?) AND date_of_birth = ? AND deleted_at IS NULL LIMIT 1")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setString(2, firstName);
                    ps.setString(3, lastName != null ? lastName : "");
                    ps.setDate(4, Date.valueOf(dobStr));
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            throw new ProblemJson.ApiException(409, "HRM01_DUPLICATE_IDENTITY", "Conflict",
                                    "Potential duplicate person detected matching name and date of birth.");
                        }
                    }
                }
            }

            // 4. Allocate or verify unique employee_no (HRM01-OD-02, US-021)
            String employeeNo = (requestedEmpNo != null && !requestedEmpNo.isEmpty())
                    ? requestedEmpNo
                    : allocateEmployeeNumber(conn, ctx.getTenantId());

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id FROM hrm.employees WHERE tenant_id = ? AND employee_no = ? AND deleted_at IS NULL LIMIT 1")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setString(2, employeeNo);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        throw new ProblemJson.ApiException(409, "HRM01_DUPLICATE_EMPLOYEE_NO", "Conflict",
                                "Employee number '" + employeeNo + "' already exists in this tenant.");
                    }
                }
            }

            // 5. Insert core.persons
            UUID personId = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO core.persons (id, tenant_id, first_name, last_name, display_name, date_of_birth, primary_email, status, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?)")) {
                ps.setObject(1, personId);
                ps.setObject(2, ctx.getTenantId());
                ps.setString(3, firstName);
                ps.setString(4, lastName);
                ps.setString(5, finalDisplayName);
                if (dobStr != null && !dobStr.isEmpty()) ps.setDate(6, Date.valueOf(dobStr)); else ps.setNull(6, Types.DATE);
                ps.setString(7, finalEmail);
                ps.setObject(8, ctx.getUserId());
                ps.executeUpdate();
            }

            // 6. Insert hrm.employees (initial status ACTIVE or DRAFT)
            String initialStatus = firstNonBlank(JsonUtil.str(body, "status"), "ACTIVE");
            if (!EmployeeLifecycleStateMachine.VALID_STATUSES.contains(initialStatus)) {
                throw new ProblemJson.ApiException(422, "HRM01_INVALID_STATUS", "Unprocessable Entity", "Invalid status: " + initialStatus);
            }
            UUID employeeId = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.employees (id, tenant_id, person_id, college_id, department_id, designation_id, " +
                    "employee_no, employment_type, staff_category, date_of_joining, status, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, employeeId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, personId);
                ps.setObject(4, collegeId);
                if (departmentId != null) ps.setObject(5, departmentId); else ps.setNull(5, Types.OTHER);
                if (designationId != null) ps.setObject(6, designationId); else ps.setNull(6, Types.OTHER);
                ps.setString(7, employeeNo);
                ps.setString(8, employmentType);
                ps.setString(9, staffCategory);
                if (dojStr != null && !dojStr.isEmpty()) ps.setDate(10, Date.valueOf(dojStr)); else ps.setNull(10, Types.DATE);
                ps.setString(11, initialStatus);
                ps.setObject(12, ctx.getUserId());
                ps.executeUpdate();
            }

            // 7. Initial effective-dated assignment + employment_events (US-035, US-039)
            LocalDate effFrom = (dojStr != null && !dojStr.isEmpty()) ? LocalDate.parse(dojStr) : LocalDate.now();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.employee_assignments (tenant_id, employee_id, college_id, department_id, designation_id, assignment_type, effective_from, reason, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, 'PRIMARY', ?, 'Initial appointment', ?)")) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, employeeId);
                ps.setObject(3, collegeId);
                if (departmentId != null) ps.setObject(4, departmentId); else ps.setNull(4, Types.OTHER);
                if (designationId != null) ps.setObject(5, designationId); else ps.setNull(5, Types.OTHER);
                ps.setDate(6, Date.valueOf(effFrom));
                ps.setObject(7, ctx.getUserId());
                ps.executeUpdate();
            }

            appendEmploymentEvent(conn, ctx, employeeId, "JOINED", effFrom, null,
                    "{\"status\":\"" + initialStatus + "\",\"employeeNo\":\"" + employeeNo + "\"}", "Initial employee master creation");

            recordAudit(conn, ctx, collegeId, "HRM01_EMPLOYEE_CREATED", employeeId,
                    "{\"employeeNo\":\"" + employeeNo + "\",\"status\":\"" + initialStatus + "\"}");

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("id", employeeId.toString());
            result.put("personId", personId.toString());
            result.put("employeeNo", employeeNo);
            result.put("displayName", finalDisplayName);
            result.put("status", initialStatus);
            result.put("collegeId", collegeId.toString());
            if (departmentId != null) result.put("departmentId", departmentId.toString());
            result.put("employmentType", employmentType);
            result.put("staffCategory", staffCategory);
            result.put("rowVersion", 1);

            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                saveIdempotency(conn, ctx, idempotencyKey.trim(), method, path, JsonUtil.toJson(body), 201, result);
            }
            return result;
        });
    }

    public Map<String, Object> getEmployeeProfile(Hrm01SecurityContext ctx, UUID employeeId) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> row = loadEmployeeFull(conn, ctx.getTenantId(), employeeId);
            if (row == null) {
                throw new ProblemJson.ApiException(404, "HRM01_NOT_FOUND", "Not Found", "Employee not found.");
            }
            boolean isSelf = isSelfEmployee(conn, ctx, employeeId);
            enforceReadScope(ctx, row, isSelf);

            if (ctx.isHrWriter() || isSelf) {
                row.put("identifiers", loadMaskedIdentifiers(conn, ctx.getTenantId(), UUID.fromString((String) row.get("personId"))));
            }
            return EmployeeLifecycleStateMachine.projectProfile(row, ctx, isSelf);
        });
    }

    public Map<String, Object> searchEmployees(Hrm01SecurityContext ctx, String q, String status,
                                               UUID departmentId, UUID collegeId, int limit, int offset) throws SQLException {
        int boundedLimit = Math.min(Math.max(limit, 1), MAX_PAGE_SIZE);
        int boundedOffset = Math.max(offset, 0);

        return db.withTenantTransaction(ctx, conn -> {
            UUID effectiveDept = ctx.isHod() ? ctx.getDepartmentId() : departmentId;
            if (ctx.isHod() && effectiveDept == null) {
                throw new ProblemJson.ApiException(403, "HRM01_HOD_DEPT_MISSING", "Forbidden",
                        "HOD department scope is required.");
            }
            UUID effectiveCollege = (ctx.isCollegeAdmin() || ctx.isPrincipal()) && ctx.getCollegeId() != null
                    ? ctx.getCollegeId() : collegeId;

            StringBuilder sql = new StringBuilder(
                    "SELECT e.id, e.employee_no, e.status, e.college_id, e.department_id, e.designation_id, " +
                    "e.employment_type, e.staff_category, e.date_of_joining, e.row_version, " +
                    "p.display_name, p.primary_email, d.name AS department_name, des.name AS designation_name " +
                    "FROM hrm.employees e " +
                    "JOIN core.persons p ON p.id = e.person_id " +
                    "LEFT JOIN core.departments d ON d.id = e.department_id " +
                    "LEFT JOIN hrm.designations des ON des.id = e.designation_id " +
                    "WHERE e.tenant_id = ? AND e.deleted_at IS NULL ");
            List<Object> params = new ArrayList<>();
            params.add(ctx.getTenantId());

            if (ctx.isFacultyOrSelf()) {
                sql.append("AND e.person_id = (SELECT person_id FROM iam.user_profiles WHERE id = ? AND deleted_at IS NULL LIMIT 1) ");
                params.add(ctx.getUserId());
            }
            if (effectiveCollege != null) {
                sql.append("AND e.college_id = ? ");
                params.add(effectiveCollege);
            }
            if (effectiveDept != null) {
                sql.append("AND e.department_id = ? ");
                params.add(effectiveDept);
            }
            if (status != null && !status.isEmpty()) {
                sql.append("AND e.status = ? ");
                params.add(status);
            }
            if (q != null && !q.isEmpty()) {
                sql.append("AND (p.display_name ILIKE ? OR e.employee_no ILIKE ?) ");
                params.add("%" + q + "%");
                params.add("%" + q + "%");
            }
            sql.append("ORDER BY e.created_at DESC LIMIT ? OFFSET ?");
            params.add(boundedLimit);
            params.add(boundedOffset);

            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < params.size(); i++) {
                    ps.setObject(i + 1, params.get(i));
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("id", rs.getString("id"));
                        item.put("employeeNo", rs.getString("employee_no"));
                        item.put("displayName", rs.getString("display_name"));
                        item.put("status", rs.getString("status"));
                        item.put("collegeId", rs.getString("college_id"));
                        item.put("departmentId", rs.getString("department_id"));
                        item.put("departmentName", rs.getString("department_name"));
                        item.put("designationId", rs.getString("designation_id"));
                        item.put("designationName", rs.getString("designation_name"));
                        item.put("employmentType", rs.getString("employment_type"));
                        item.put("staffCategory", rs.getString("staff_category"));
                        item.put("officialEmail", rs.getString("primary_email"));
                        item.put("rowVersion", rs.getInt("row_version"));
                        items.add(item);
                    }
                }
            }

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("items", items);
            out.put("limit", boundedLimit);
            out.put("offset", boundedOffset);
            out.put("count", items.size());
            return out;
        });
    }

    public Map<String, Object> updateEmployee(Hrm01SecurityContext ctx, UUID employeeId, Map<String, Object> body) throws SQLException {
        requireHrWriter(ctx, "Only HR Manager (R17) or HR Officer (R18) may update employee profiles.");

        if (body.containsKey("employeeNo")) {
            throw new ProblemJson.ApiException(422, "HRM01_EMPLOYEE_NO_IMMUTABLE", "Unprocessable Entity",
                    "Business employeeNo is immutable across updates, transfers, and promotions.");
        }
        Integer expectedVersion = JsonUtil.integer(body, "rowVersion");
        if (expectedVersion == null) {
            throw new ProblemJson.ApiException(422, "HRM01_VERSION_REQUIRED", "Unprocessable Entity",
                    "Optimistic concurrency rowVersion is required.");
        }

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> existing = loadEmployeeFull(conn, ctx.getTenantId(), employeeId);
            if (existing == null) {
                throw new ProblemJson.ApiException(404, "HRM01_NOT_FOUND", "Not Found", "Employee not found.");
            }
            int currentVersion = ((Number) existing.get("rowVersion")).intValue();
            if (currentVersion != expectedVersion.intValue()) {
                throw new ProblemJson.ApiException(409, "HRM01_CONCURRENCY_CONFLICT", "Conflict",
                        "Stale rowVersion: expected " + currentVersion + ", got " + expectedVersion);
            }

            boolean touchesCoreIdentity = body.containsKey("firstName") || body.containsKey("lastName")
                    || body.containsKey("dateOfBirth") || body.containsKey("dateOfJoining");

            // Dual-control for HR Officer (R18) on core identity corrections (HRM01-OD-06, US-033)
            if (touchesCoreIdentity && ctx.isHrOfficer()) {
                String reasonCode = requireNonBlank(JsonUtil.str(body, "reasonCode"), "reasonCode");
                UUID crId = createChangeRequest(conn, ctx, employeeId,
                        UUID.fromString((String) existing.get("collegeId")),
                        "IDENTITY_CORRECTION", JsonUtil.toJson(body), reasonCode, JsonUtil.str(body, "reasonDetail"), null);
                Map<String, Object> pending = new LinkedHashMap<>();
                pending.put("status", "PENDING_APPROVAL");
                pending.put("changeRequestId", crId.toString());
                pending.put("message", "Core identity correction submitted for HR Manager (R17) approval.");
                return pending;
            }

            // Direct update by HR Manager (R17) or operational fields by R18
            String employmentType = firstNonBlank(JsonUtil.str(body, "employmentType"), (String) existing.get("employmentType"));
            String staffCategory = firstNonBlank(JsonUtil.str(body, "staffCategory"), (String) existing.get("staffCategory"));
            int updated = 0;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.employees SET employment_type = ?, staff_category = ?, row_version = row_version + 1, " +
                    "updated_at = now(), updated_by = ? WHERE id = ? AND tenant_id = ? AND row_version = ? AND deleted_at IS NULL")) {
                ps.setString(1, employmentType);
                ps.setString(2, staffCategory);
                ps.setObject(3, ctx.getUserId());
                ps.setObject(4, employeeId);
                ps.setObject(5, ctx.getTenantId());
                ps.setInt(6, expectedVersion);
                updated = ps.executeUpdate();
            }
            if (updated == 0) {
                throw new ProblemJson.ApiException(409, "HRM01_CONCURRENCY_CONFLICT", "Conflict", "Concurrent modification detected.");
            }

            if (touchesCoreIdentity || body.containsKey("displayName") || body.containsKey("gender")) {
                UUID personId = UUID.fromString((String) existing.get("personId"));
                String firstName = firstNonBlank(JsonUtil.str(body, "firstName"), (String) existing.get("firstName"));
                String lastName = JsonUtil.str(body, "lastName") != null ? JsonUtil.str(body, "lastName") : (String) existing.get("lastName");
                String displayName = firstNonBlank(JsonUtil.str(body, "displayName"), (String) existing.get("displayName"));
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE core.persons SET first_name = ?, last_name = ?, display_name = ?, row_version = row_version + 1, " +
                        "updated_at = now(), updated_by = ? WHERE id = ? AND tenant_id = ?")) {
                    ps.setString(1, firstName);
                    ps.setString(2, lastName);
                    ps.setString(3, displayName);
                    ps.setObject(4, ctx.getUserId());
                    ps.setObject(5, personId);
                    ps.setObject(6, ctx.getTenantId());
                    ps.executeUpdate();
                }
            }

            recordAudit(conn, ctx, UUID.fromString((String) existing.get("collegeId")),
                    "HRM01_EMPLOYEE_UPDATED", employeeId, "{\"rowVersion\":" + (expectedVersion + 1) + "}");
            return loadEmployeeFull(conn, ctx.getTenantId(), employeeId);
        });
    }

    public Map<String, Object> deactivateEmployee(Hrm01SecurityContext ctx, UUID employeeId, String reason) throws SQLException {
        if (!ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM01_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) may deactivate an employee record.");
        }
        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> existing = loadEmployeeFull(conn, ctx.getTenantId(), employeeId);
            if (existing == null) {
                throw new ProblemJson.ApiException(404, "HRM01_NOT_FOUND", "Not Found", "Employee not found.");
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.employees SET status = 'EXITED', deleted_at = now(), updated_at = now(), updated_by = ? " +
                    "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, ctx.getUserId());
                ps.setObject(2, employeeId);
                ps.setObject(3, ctx.getTenantId());
                ps.executeUpdate();
            }
            appendEmploymentEvent(conn, ctx, employeeId, "TERMINATED", LocalDate.now(),
                    "{\"status\":\"" + existing.get("status") + "\"}", "{\"status\":\"EXITED\"}",
                    firstNonBlank(reason, "Deactivated via HRM-01"));
            recordAudit(conn, ctx, UUID.fromString((String) existing.get("collegeId")),
                    "HRM01_EMPLOYEE_DEACTIVATED", employeeId, "{\"status\":\"EXITED\"}");
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", employeeId.toString());
            out.put("status", "EXITED");
            out.put("deactivated", true);
            return out;
        });
    }

    // =========================================================================
    // S2: Contacts, Emergency Contacts, Qualifications, Experience, Doc Refs, Assignments
    // =========================================================================

    public Map<String, Object> addContact(Hrm01SecurityContext ctx, UUID employeeId, Map<String, Object> body) throws SQLException {
        requireHrWriter(ctx, "Only HR roles may update employee contacts.");
        String channel = requireNonBlank(JsonUtil.str(body, "channel"), "channel"); // EMAIL, PHONE
        String scope = firstNonBlank(JsonUtil.str(body, "scope"), "OFFICIAL"); // OFFICIAL (T2), PERSONAL (T3)
        String value = requireNonBlank(JsonUtil.str(body, "value"), "value");

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> emp = requireEmployee(conn, ctx.getTenantId(), employeeId);
            UUID personId = UUID.fromString((String) emp.get("personId"));
            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO core.person_contacts (id, tenant_id, person_id, contact_type, contact_value, is_primary, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, personId);
                ps.setString(4, scope + "_" + channel);
                ps.setString(5, value);
                ps.setBoolean(6, "OFFICIAL".equalsIgnoreCase(scope));
                ps.setObject(7, ctx.getUserId());
                ps.executeUpdate();
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", id.toString());
            out.put("employeeId", employeeId.toString());
            out.put("scope", scope);
            out.put("channel", channel);
            out.put("tier", "OFFICIAL".equalsIgnoreCase(scope) ? "T2" : "T3");
            return out;
        });
    }

    public Map<String, Object> addEmergencyContact(Hrm01SecurityContext ctx, UUID employeeId, Map<String, Object> body) throws SQLException {
        requireHrWriter(ctx, "Only HR roles may maintain emergency contacts.");
        String name = requireNonBlank(JsonUtil.str(body, "name"), "name");
        String relationship = requireNonBlank(JsonUtil.str(body, "relationship"), "relationship");
        String phone = requireNonBlank(JsonUtil.str(body, "phone"), "phone");

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> emp = requireEmployee(conn, ctx.getTenantId(), employeeId);
            UUID personId = UUID.fromString((String) emp.get("personId"));
            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO core.person_emergency_contacts (id, tenant_id, person_id, name, relationship, phone, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, personId);
                ps.setString(4, name);
                ps.setString(5, relationship);
                ps.setString(6, phone);
                ps.setObject(7, ctx.getUserId());
                ps.executeUpdate();
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", id.toString());
            out.put("employeeId", employeeId.toString());
            out.put("name", name);
            out.put("relationship", relationship);
            out.put("tier", "T3");
            return out;
        });
    }

    public Map<String, Object> addQualification(Hrm01SecurityContext ctx, UUID employeeId, Map<String, Object> body) throws SQLException {
        requireHrWriter(ctx, "Only HR roles may record qualifications.");
        String levelCode = firstNonBlank(JsonUtil.str(body, "levelCode"), "PG");
        String degree = requireNonBlank(JsonUtil.str(body, "degree"), "degree");
        String institution = JsonUtil.str(body, "institution");
        Integer year = JsonUtil.integer(body, "yearOfPassing");

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> emp = requireEmployee(conn, ctx.getTenantId(), employeeId);
            UUID personId = UUID.fromString((String) emp.get("personId"));
            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO core.person_qualifications (id, tenant_id, person_id, level_code, degree, institution, year_of_passing, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, personId);
                ps.setString(4, levelCode);
                ps.setString(5, degree);
                ps.setString(6, institution);
                if (year != null) ps.setShort(7, year.shortValue()); else ps.setNull(7, Types.SMALLINT);
                ps.setObject(8, ctx.getUserId());
                ps.executeUpdate();
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", id.toString());
            out.put("employeeId", employeeId.toString());
            out.put("degree", degree);
            return out;
        });
    }

    public Map<String, Object> addDocumentRef(Hrm01SecurityContext ctx, UUID employeeId, Map<String, Object> body) throws SQLException {
        requireHrWriter(ctx, "Only HR roles may register document metadata.");
        UUID documentId = parseUuidOr(JsonUtil.str(body, "documentId"), null);
        if (documentId == null) {
            throw new ProblemJson.ApiException(422, "HRM01_DOCUMENT_ID_REQUIRED", "Unprocessable Entity", "Shared Document Service documentId is required.");
        }
        String docType = requireNonBlank(JsonUtil.str(body, "documentType"), "documentType");
        String title = JsonUtil.str(body, "title");

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> emp = requireEmployee(conn, ctx.getTenantId(), employeeId);
            UUID collegeId = UUID.fromString((String) emp.get("collegeId"));
            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.employee_document_refs (id, tenant_id, employee_id, college_id, document_id, document_type, title, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, employeeId);
                ps.setObject(4, collegeId);
                ps.setObject(5, documentId);
                ps.setString(6, docType);
                ps.setString(7, title);
                ps.setObject(8, ctx.getUserId());
                ps.executeUpdate();
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", id.toString());
            out.put("employeeId", employeeId.toString());
            out.put("documentId", documentId.toString());
            out.put("documentType", docType);
            out.put("verificationStatus", "PENDING");
            return out;
        });
    }

    public Map<String, Object> addIdentifier(Hrm01SecurityContext ctx, UUID employeeId, Map<String, Object> body) throws SQLException {
        requireHrWriter(ctx, "Only HR roles may record T4 identifiers.");
        String idType = requireNonBlank(JsonUtil.str(body, "idType"), "idType");
        String rawValue = requireNonBlank(JsonUtil.str(body, "value"), "value");
        String masked = EmployeeLifecycleStateMachine.maskIdentifier(rawValue);
        byte[] hashBytes = sha256Bytes(rawValue);
        // Envelope ciphertext placeholder (never stores plaintext in value_ciphertext)
        byte[] cipherBytes = ("ENC_V1:" + masked).getBytes(StandardCharsets.UTF_8);

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> emp = requireEmployee(conn, ctx.getTenantId(), employeeId);
            UUID personId = UUID.fromString((String) emp.get("personId"));
            UUID id = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO core.person_identifiers (id, tenant_id, person_id, id_type, masked_value, value_ciphertext, value_hash, created_by) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, id);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, personId);
                ps.setString(4, idType);
                ps.setString(5, masked);
                ps.setBytes(6, cipherBytes);
                ps.setBytes(7, hashBytes);
                ps.setObject(8, ctx.getUserId());
                ps.executeUpdate();
            }
            recordAudit(conn, ctx, UUID.fromString((String) emp.get("collegeId")),
                    "HRM01_T4_IDENTIFIER_RECORDED", employeeId, "{\"idType\":\"" + idType + "\"}");
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", id.toString());
            out.put("idType", idType);
            out.put("maskedValue", masked);
            out.put("tier", "T4");
            return out;
        });
    }

    public Map<String, Object> assignEmployee(Hrm01SecurityContext ctx, UUID employeeId, Map<String, Object> body) throws SQLException {
        requireHrWriter(ctx, "Only HR roles may record assignments.");
        String assignmentType = firstNonBlank(JsonUtil.str(body, "assignmentType"), "PRIMARY");
        String effFromStr = requireNonBlank(JsonUtil.str(body, "effectiveFrom"), "effectiveFrom");
        LocalDate effFrom = LocalDate.parse(effFromStr);
        String effToStr = JsonUtil.str(body, "effectiveTo");
        LocalDate effTo = (effToStr != null && !effToStr.isEmpty()) ? LocalDate.parse(effToStr) : null;
        if (effTo != null && effTo.isBefore(effFrom)) {
            throw new ProblemJson.ApiException(422, "HRM01_INVALID_DATES", "Unprocessable Entity", "effectiveTo cannot precede effectiveFrom.");
        }
        UUID departmentId = parseOptionalUuid(JsonUtil.str(body, "departmentId"));
        UUID designationId = parseOptionalUuid(JsonUtil.str(body, "designationId"));
        UUID campusId = parseOptionalUuid(JsonUtil.str(body, "campusId"));
        String reason = firstNonBlank(JsonUtil.str(body, "reason"), "Assignment change");

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> emp = requireEmployee(conn, ctx.getTenantId(), employeeId);
            UUID collegeId = parseUuidOr(JsonUtil.str(body, "collegeId"), UUID.fromString((String) emp.get("collegeId")));
            ensureCollegeInTenant(conn, ctx.getTenantId(), collegeId);
            if (departmentId != null) ensureDepartmentInTenant(conn, ctx.getTenantId(), departmentId);

            if ("PRIMARY".equals(assignmentType)) {
                // Close prior active primary assignment non-destructively (US-035)
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, effective_from FROM hrm.employee_assignments " +
                        "WHERE tenant_id = ? AND employee_id = ? AND assignment_type = 'PRIMARY' AND effective_to IS NULL AND deleted_at IS NULL")) {
                    ps.setObject(1, ctx.getTenantId());
                    ps.setObject(2, employeeId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            LocalDate prevFrom = rs.getDate("effective_from").toLocalDate();
                            if (!effFrom.isAfter(prevFrom)) {
                                throw new ProblemJson.ApiException(422, "HRM01_OVERLAPPING_ASSIGNMENT", "Unprocessable Entity",
                                        "New primary assignment effectiveFrom must be after current primary effectiveFrom (" + prevFrom + ").");
                            }
                            try (PreparedStatement upd = conn.prepareStatement(
                                    "UPDATE hrm.employee_assignments SET effective_to = ?, updated_at = now(), updated_by = ? WHERE id = ?")) {
                                upd.setDate(1, Date.valueOf(effFrom.minusDays(1)));
                                upd.setObject(2, ctx.getUserId());
                                upd.setObject(3, rs.getObject("id"));
                                upd.executeUpdate();
                            }
                        }
                    }
                }
            }

            UUID assignId = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.employee_assignments (id, tenant_id, employee_id, college_id, campus_id, department_id, designation_id, " +
                    "assignment_type, effective_from, effective_to, reason, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setObject(1, assignId);
                ps.setObject(2, ctx.getTenantId());
                ps.setObject(3, employeeId);
                ps.setObject(4, collegeId);
                if (campusId != null) ps.setObject(5, campusId); else ps.setNull(5, Types.OTHER);
                if (departmentId != null) ps.setObject(6, departmentId); else ps.setNull(6, Types.OTHER);
                if (designationId != null) ps.setObject(7, designationId); else ps.setNull(7, Types.OTHER);
                ps.setString(8, assignmentType);
                ps.setDate(9, Date.valueOf(effFrom));
                if (effTo != null) ps.setDate(10, Date.valueOf(effTo)); else ps.setNull(10, Types.DATE);
                ps.setString(11, reason);
                ps.setObject(12, ctx.getUserId());
                ps.executeUpdate();
            }

            if ("PRIMARY".equals(assignmentType)) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE hrm.employees SET college_id = ?, department_id = COALESCE(?, department_id), " +
                        "designation_id = COALESCE(?, designation_id), updated_at = now(), updated_by = ? WHERE id = ? AND tenant_id = ?")) {
                    ps.setObject(1, collegeId);
                    if (departmentId != null) ps.setObject(2, departmentId); else ps.setNull(2, Types.OTHER);
                    if (designationId != null) ps.setObject(3, designationId); else ps.setNull(3, Types.OTHER);
                    ps.setObject(4, ctx.getUserId());
                    ps.setObject(5, employeeId);
                    ps.setObject(6, ctx.getTenantId());
                    ps.executeUpdate();
                }
            }

            appendEmploymentEvent(conn, ctx, employeeId, "TRANSFERRED", effFrom, null,
                    "{\"assignmentId\":\"" + assignId + "\",\"assignmentType\":\"" + assignmentType + "\"}", reason);
            recordAudit(conn, ctx, collegeId, "HRM01_ASSIGNMENT_RECORDED", employeeId, "{\"assignmentId\":\"" + assignId + "\"}");

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", assignId.toString());
            out.put("employeeId", employeeId.toString());
            out.put("assignmentType", assignmentType);
            out.put("effectiveFrom", effFrom.toString());
            if (effTo != null) out.put("effectiveTo", effTo.toString());
            return out;
        });
    }

    public Map<String, Object> getAssignmentTimeline(Hrm01SecurityContext ctx, UUID employeeId, String asOfDateStr) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> emp = requireEmployee(conn, ctx.getTenantId(), employeeId);
            boolean isSelf = isSelfEmployee(conn, ctx, employeeId);
            enforceReadScope(ctx, emp, isSelf);

            StringBuilder sql = new StringBuilder(
                    "SELECT id, college_id, campus_id, department_id, designation_id, assignment_type, effective_from, effective_to, reason " +
                    "FROM hrm.employee_assignments WHERE tenant_id = ? AND employee_id = ? AND deleted_at IS NULL ");
            if (asOfDateStr != null && !asOfDateStr.isEmpty()) {
                sql.append("AND effective_from <= ? AND (effective_to IS NULL OR effective_to >= ?) ");
            }
            sql.append("ORDER BY effective_from DESC");

            List<Map<String, Object>> rows = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                ps.setObject(1, ctx.getTenantId());
                ps.setObject(2, employeeId);
                if (asOfDateStr != null && !asOfDateStr.isEmpty()) {
                    Date d = Date.valueOf(asOfDateStr);
                    ps.setDate(3, d);
                    ps.setDate(4, d);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getString("id"));
                        m.put("collegeId", rs.getString("college_id"));
                        m.put("campusId", rs.getString("campus_id"));
                        m.put("departmentId", rs.getString("department_id"));
                        m.put("designationId", rs.getString("designation_id"));
                        m.put("assignmentType", rs.getString("assignment_type"));
                        m.put("effectiveFrom", rs.getString("effective_from"));
                        m.put("effectiveTo", rs.getString("effective_to"));
                        m.put("reason", rs.getString("reason"));
                        rows.add(m);
                    }
                }
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("employeeId", employeeId.toString());
            out.put("assignments", rows);
            return out;
        });
    }

    // =========================================================================
    // S3: Lifecycle State Transitions & SoD Approval
    // =========================================================================

    public Map<String, Object> transitionStatus(Hrm01SecurityContext ctx, UUID employeeId, Map<String, Object> body) throws SQLException {
        requireHrWriter(ctx, "Only HR roles may request or execute status transitions.");
        String toStatus = requireNonBlank(JsonUtil.str(body, "toStatus"), "toStatus");
        String reason = requireNonBlank(JsonUtil.str(body, "reason"), "reason");
        String effDateStr = firstNonBlank(JsonUtil.str(body, "effectiveDate"), LocalDate.now().toString());

        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> emp = requireEmployee(conn, ctx.getTenantId(), employeeId);
            String fromStatus = (String) emp.get("status");
            EmployeeLifecycleStateMachine.validateTransition(fromStatus, toStatus, reason);

            if (ctx.isHrOfficer()) {
                UUID crId = createChangeRequest(conn, ctx, employeeId,
                        UUID.fromString((String) emp.get("collegeId")),
                        "STATUS_TRANSITION", JsonUtil.toJson(body), "STATUS_CHANGE", reason, LocalDate.parse(effDateStr));
                Map<String, Object> pending = new LinkedHashMap<>();
                pending.put("status", "PENDING_APPROVAL");
                pending.put("changeRequestId", crId.toString());
                pending.put("targetStatus", toStatus);
                return pending;
            }

            applyStatusUpdate(conn, ctx, employeeId, UUID.fromString((String) emp.get("collegeId")), fromStatus, toStatus, reason, LocalDate.parse(effDateStr));
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", employeeId.toString());
            out.put("fromStatus", fromStatus);
            out.put("status", toStatus);
            return out;
        });
    }

    public Map<String, Object> approveChangeRequest(Hrm01SecurityContext ctx, UUID requestId, Map<String, Object> body) throws SQLException {
        if (!ctx.isHrManager()) {
            throw new ProblemJson.ApiException(403, "HRM01_FORBIDDEN", "Forbidden",
                    "Only HR Manager (R17) may approve dual-control change requests.");
        }
        return db.withTenantTransaction(ctx, conn -> {
            UUID employeeId;
            UUID collegeId;
            UUID requesterId;
            String requestType;
            String payloadJson;
            String status;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT employee_id, college_id, requester_id, request_type, payload::text AS payload, status " +
                    "FROM hrm.employee_change_requests WHERE id = ? AND tenant_id = ?")) {
                ps.setObject(1, requestId);
                ps.setObject(2, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new ProblemJson.ApiException(404, "HRM01_CR_NOT_FOUND", "Not Found", "Change request not found.");
                    }
                    employeeId = UUID.fromString(rs.getString("employee_id"));
                    collegeId = UUID.fromString(rs.getString("college_id"));
                    requesterId = UUID.fromString(rs.getString("requester_id"));
                    requestType = rs.getString("request_type");
                    payloadJson = rs.getString("payload");
                    status = rs.getString("status");
                }
            }
            if (!"PENDING".equals(status)) {
                throw new ProblemJson.ApiException(409, "HRM01_CR_ALREADY_DECIDED", "Conflict", "Change request is already " + status);
            }
            // Segregation of Duties (US-019): requester != approver
            if (requesterId.equals(ctx.getUserId())) {
                throw new ProblemJson.ApiException(403, "HRM01_SOD_SELF_APPROVAL_DENIED", "Forbidden",
                        "Segregation of duties violation: requester cannot approve their own change request.");
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE hrm.employee_change_requests SET status = 'APPROVED', approver_id = ?, decision_note = ?, " +
                    "decided_at = now(), updated_at = now(), row_version = row_version + 1 WHERE id = ? AND tenant_id = ?")) {
                ps.setObject(1, ctx.getUserId());
                ps.setString(2, firstNonBlank(JsonUtil.str(body, "decisionNote"), "Approved by HR Manager"));
                ps.setObject(3, requestId);
                ps.setObject(4, ctx.getTenantId());
                ps.executeUpdate();
            }

            Map<String, Object> payload = JsonUtil.parseObject(payloadJson);
            if ("STATUS_TRANSITION".equals(requestType)) {
                Map<String, Object> emp = requireEmployee(conn, ctx.getTenantId(), employeeId);
                applyStatusUpdate(conn, ctx, employeeId, collegeId, (String) emp.get("status"),
                        JsonUtil.str(payload, "toStatus"), JsonUtil.str(payload, "reason"), LocalDate.now());
            }

            recordAudit(conn, ctx, collegeId, "HRM01_CHANGE_REQUEST_APPROVED", requestId, "{\"requestType\":\"" + requestType + "\"}");
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("id", requestId.toString());
            out.put("status", "APPROVED");
            return out;
        });
    }

    // =========================================================================
    // S4: Downstream Consumer Contracts & CADM-04 / CADM-09 Unblock
    // =========================================================================

    public Map<String, Object> getDirectoryProjection(Hrm01SecurityContext ctx, UUID collegeId, String q, int limit) throws SQLException {
        // Allowlisted T1/T2 directory projection for CADM-04, R04, R05, R08 (US-047, US-048)
        int bounded = Math.min(Math.max(limit, 1), MAX_PAGE_SIZE);
        return db.withTenantTransaction(ctx, conn -> {
            UUID targetCollege = (ctx.isCollegeAdmin() || ctx.isPrincipal()) && ctx.getCollegeId() != null
                    ? ctx.getCollegeId() : collegeId;
            StringBuilder sql = new StringBuilder(
                    "SELECT e.id, e.employee_no, e.status, e.college_id, e.department_id, e.staff_category, " +
                    "p.display_name, p.primary_email AS official_email, d.name AS department_name, des.name AS designation_name " +
                    "FROM hrm.employees e " +
                    "JOIN core.persons p ON p.id = e.person_id " +
                    "LEFT JOIN core.departments d ON d.id = e.department_id " +
                    "LEFT JOIN hrm.designations des ON des.id = e.designation_id " +
                    "WHERE e.tenant_id = ? AND e.deleted_at IS NULL ");
            List<Object> params = new ArrayList<>();
            params.add(ctx.getTenantId());
            if (targetCollege != null) { sql.append("AND e.college_id = ? "); params.add(targetCollege); }
            if (ctx.isHod() && ctx.getDepartmentId() != null) { sql.append("AND e.department_id = ? "); params.add(ctx.getDepartmentId()); }
            if (q != null && !q.isEmpty()) { sql.append("AND (p.display_name ILIKE ? OR e.employee_no ILIKE ?) "); params.add("%" + q + "%"); params.add("%" + q + "%"); }
            sql.append("ORDER BY p.display_name ASC LIMIT ?");
            params.add(bounded);

            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("employeeId", rs.getString("id"));
                        m.put("employeeNo", rs.getString("employee_no"));
                        m.put("displayName", rs.getString("display_name"));
                        m.put("status", rs.getString("status"));
                        m.put("collegeId", rs.getString("college_id"));
                        m.put("departmentId", rs.getString("department_id"));
                        m.put("departmentName", rs.getString("department_name"));
                        m.put("designationName", rs.getString("designation_name"));
                        m.put("staffCategory", rs.getString("staff_category"));
                        m.put("officialEmail", rs.getString("official_email"));
                        items.add(m);
                    }
                }
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("source", "HRM-01");
            out.put("tier", "T1_T2_DIRECTORY");
            out.put("items", items);
            return out;
        });
    }

    public Map<String, Object> getActiveFacultyForAcademic(Hrm01SecurityContext ctx, UUID collegeId) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            UUID targetCollege = collegeId != null ? collegeId : ctx.getCollegeId();
            StringBuilder sql = new StringBuilder(
                    "SELECT e.id, e.employee_no, e.college_id, e.department_id, p.display_name, d.name AS department_name " +
                    "FROM hrm.employees e JOIN core.persons p ON p.id = e.person_id " +
                    "LEFT JOIN core.departments d ON d.id = e.department_id " +
                    "WHERE e.tenant_id = ? AND e.deleted_at IS NULL AND e.status = 'ACTIVE' AND e.staff_category = 'TEACHING' ");
            List<Object> params = new ArrayList<>();
            params.add(ctx.getTenantId());
            if (targetCollege != null) { sql.append("AND e.college_id = ? "); params.add(targetCollege); }
            sql.append("ORDER BY p.display_name ASC LIMIT 200");

            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("employeeId", rs.getString("id"));
                        m.put("employeeNo", rs.getString("employee_no"));
                        m.put("displayName", rs.getString("display_name"));
                        m.put("collegeId", rs.getString("college_id"));
                        m.put("departmentId", rs.getString("department_id"));
                        m.put("departmentName", rs.getString("department_name"));
                        items.add(m);
                    }
                }
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("items", items);
            return out;
        });
    }

    public Map<String, Object> getEmployeeContextBatch(Hrm01SecurityContext ctx, List<String> employeeIds) throws SQLException {
        if (employeeIds.size() > MAX_BATCH_SIZE) {
            throw new ProblemJson.ApiException(422, "HRM01_BATCH_LIMIT_EXCEEDED", "Unprocessable Entity",
                    "Maximum batch size is " + MAX_BATCH_SIZE);
        }
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> contexts = new ArrayList<>();
            for (String rawId : employeeIds) {
                UUID empId = parseOptionalUuid(rawId);
                if (empId == null) continue;
                Map<String, Object> row = loadEmployeeFull(conn, ctx.getTenantId(), empId);
                if (row != null) {
                    Map<String, Object> c = new LinkedHashMap<>();
                    c.put("employeeRef", row.get("id"));
                    c.put("employeeNo", row.get("employeeNo"));
                    c.put("displayName", row.get("displayName"));
                    c.put("employmentStatus", row.get("status"));
                    c.put("collegeId", row.get("collegeId"));
                    c.put("departmentId", row.get("departmentId"));
                    c.put("designationId", row.get("designationId"));
                    contexts.add(c);
                }
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("items", contexts);
            return out;
        });
    }

    public Map<String, Object> linkUserAccount(Hrm01SecurityContext ctx, UUID employeeId, UUID userProfileId) throws SQLException {
        requireHrWriter(ctx, "Only HR roles may link user profiles.");
        return db.withTenantTransaction(ctx, conn -> {
            Map<String, Object> emp = requireEmployee(conn, ctx.getTenantId(), employeeId);
            UUID personId = UUID.fromString((String) emp.get("personId"));
            int upd;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE iam.user_profiles SET person_id = ?, updated_at = now(), updated_by = ? " +
                    "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                ps.setObject(1, personId);
                ps.setObject(2, ctx.getUserId());
                ps.setObject(3, userProfileId);
                ps.setObject(4, ctx.getTenantId());
                upd = ps.executeUpdate();
            }
            if (upd == 0) {
                throw new ProblemJson.ApiException(404, "HRM01_USER_PROFILE_NOT_FOUND", "Not Found", "IAM user profile not found in tenant.");
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("employeeId", employeeId.toString());
            out.put("personId", personId.toString());
            out.put("userProfileId", userProfileId.toString());
            out.put("linked", true);
            return out;
        });
    }

    public Map<String, Object> listDesignations(Hrm01SecurityContext ctx) throws SQLException {
        return db.withTenantTransaction(ctx, conn -> {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, code, name, grade, category, is_active FROM hrm.designations WHERE tenant_id = ? AND deleted_at IS NULL ORDER BY name")) {
                ps.setObject(1, ctx.getTenantId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getString("id"));
                        m.put("code", rs.getString("code"));
                        m.put("name", rs.getString("name"));
                        m.put("grade", rs.getString("grade"));
                        m.put("category", rs.getString("category"));
                        m.put("isActive", rs.getBoolean("is_active"));
                        items.add(m);
                    }
                }
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("items", items);
            return out;
        });
    }

    // =========================================================================
    // Internal Helpers
    // =========================================================================

    private String allocateEmployeeNumber(Connection conn, UUID tenantId) throws SQLException {
        int year = Year.now().getValue();
        long nextSeq = 1L;
        java.sql.Savepoint sp = conn.setSavepoint("sp_emp_seq");
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO core.number_sequences (tenant_id, scope_key, prefix, next_value) " +
                "VALUES (?, 'HRM_EMPLOYEE_NO', ?, 1) " +
                "ON CONFLICT (tenant_id, scope_key) DO UPDATE SET next_value = core.number_sequences.next_value + 1 " +
                "RETURNING next_value")) {
            ps.setObject(1, tenantId);
            ps.setString(2, "EMP-" + year + "-");
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) nextSeq = rs.getLong(1);
            }
            conn.releaseSavepoint(sp);
        } catch (SQLException e) {
            conn.rollback(sp);
            try (PreparedStatement cnt = conn.prepareStatement(
                    "SELECT count(*)::bigint + 1 FROM hrm.employees WHERE tenant_id = ?")) {
                cnt.setObject(1, tenantId);
                try (ResultSet rs = cnt.executeQuery()) {
                    if (rs.next()) nextSeq = rs.getLong(1);
                }
            }
        }
        return String.format("EMP-%d-%06d", year, nextSeq);
    }

    private void applyStatusUpdate(Connection conn, Hrm01SecurityContext ctx, UUID employeeId, UUID collegeId,
                                   String fromStatus, String toStatus, String reason, LocalDate effDate) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE hrm.employees SET status = ?, updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
            ps.setString(1, toStatus);
            ps.setObject(2, ctx.getUserId());
            ps.setObject(3, employeeId);
            ps.setObject(4, ctx.getTenantId());
            ps.executeUpdate();
        }
        appendEmploymentEvent(conn, ctx, employeeId, mapEventType(toStatus), effDate,
                "{\"status\":\"" + fromStatus + "\"}", "{\"status\":\"" + toStatus + "\"}", reason);
        recordAudit(conn, ctx, collegeId, "HRM01_STATUS_TRANSITION", employeeId,
                "{\"from\":\"" + fromStatus + "\",\"to\":\"" + toStatus + "\"}");
    }

    private static String mapEventType(String toStatus) {
        if ("SUSPENDED".equals(toStatus)) return "SUSPENDED";
        if ("EXITED".equals(toStatus)) return "RESIGNED";
        if ("RETIRED".equals(toStatus)) return "RETIRED";
        if ("ACTIVE".equals(toStatus)) return "CONFIRMED";
        return "CONFIRMED";
    }

    /**
     * Additive HRM-07 exit status & expected_exit_date handoff contract (Step 0 Option A).
     * Maps ON_NOTICE -> NOTICE_PERIOD, SEPARATED/TERMINATED -> EXITED, RETIRED -> RETIRED, DECEASED -> DECEASED.
     */
    public Map<String, Object> handleHrm07StatusHandoff(final Hrm01SecurityContext ctx, final Map<String, Object> body) {
        String role = ctx.getRoleCode();
        if (!("HR_MANAGER".equals(role) || "PRINCIPAL".equals(role) || "VICE_PRINCIPAL".equals(role)
                || "REGISTRAR".equals(role) || "DEAN".equals(role) || "SERVICE_CLIENT".equals(role))) {
            throw new ProblemJson.ApiException(403, "HRM01_FORBIDDEN", "Forbidden",
                    "Role " + role + " is not authorized for HRM-07 status handoff.");
        }
        final UUID empId = UUID.fromString(JsonUtil.str(body, "employeeId"));
        String rawTarget = JsonUtil.str(body, "targetStatus");
        if (rawTarget == null || rawTarget.trim().isEmpty()) {
            throw new ProblemJson.ApiException(400, "HRM01_BAD_REQUEST", "Bad Request", "targetStatus is required.");
        }
        String upper = rawTarget.trim().toUpperCase();
        final String mappedStatus;
        if ("ON_NOTICE".equals(upper) || "NOTICE_PERIOD".equals(upper)) mappedStatus = "NOTICE_PERIOD";
        else if ("SEPARATED".equals(upper) || "TERMINATED".equals(upper) || "EXITED".equals(upper)) mappedStatus = "EXITED";
        else if ("RETIRED".equals(upper)) mappedStatus = "RETIRED";
        else if ("DECEASED".equals(upper)) mappedStatus = "DECEASED";
        else if ("ACTIVE".equals(upper)) mappedStatus = "ACTIVE";
        else throw new ProblemJson.ApiException(400, "HRM01_INVALID_STATUS", "Bad Request", "Unsupported targetStatus: " + rawTarget);

        final String exitReason = JsonUtil.str(body, "exitReason");
        final LocalDate expectedExitDate = parseIsoDateOptional(JsonUtil.str(body, "expectedExitDate"));
        final LocalDate dateOfExit = parseIsoDateOptional(JsonUtil.str(body, "dateOfExit"));
        final LocalDate effDate = parseIsoDateOptional(JsonUtil.str(body, "effectiveDate"));
        final LocalDate eventDate = effDate != null ? effDate : LocalDate.now();

        try {
            return db.withTenantTransaction(ctx, new Hrm01Database.SqlWork<Map<String, Object>>() {
                @Override
                public Map<String, Object> apply(Connection conn) throws SQLException {
                    String currentStatus = null;
                    UUID collegeId = null;
                    try (PreparedStatement sel = conn.prepareStatement(
                            "SELECT status, college_id FROM hrm.employees WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                        sel.setObject(1, empId);
                        sel.setObject(2, ctx.getTenantId());
                        try (ResultSet rs = sel.executeQuery()) {
                            if (!rs.next()) {
                                throw new ProblemJson.ApiException(404, "HRM01_NOT_FOUND", "Not Found", "Employee not found.");
                            }
                            currentStatus = rs.getString("status");
                            collegeId = (UUID) rs.getObject("college_id");
                        }
                    }

                    boolean clearExit = "ACTIVE".equals(mappedStatus);
                    try (PreparedStatement upd = conn.prepareStatement(
                            "UPDATE hrm.employees SET status = ?, " +
                            "expected_exit_date = CASE WHEN ? THEN NULL ELSE COALESCE(?, expected_exit_date) END, " +
                            "date_of_exit = CASE WHEN ? THEN NULL ELSE COALESCE(?, date_of_exit) END, " +
                            "exit_reason = CASE WHEN ? THEN NULL ELSE COALESCE(?, exit_reason) END, " +
                            "updated_at = now(), updated_by = ?, row_version = row_version + 1 " +
                            "WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL")) {
                        upd.setString(1, mappedStatus);
                        upd.setBoolean(2, clearExit);
                        upd.setDate(3, expectedExitDate == null ? null : Date.valueOf(expectedExitDate));
                        upd.setBoolean(4, clearExit);
                        upd.setDate(5, dateOfExit == null ? null : Date.valueOf(dateOfExit));
                        upd.setBoolean(6, clearExit);
                        upd.setString(7, exitReason);
                        upd.setObject(8, ctx.getUserId());
                        upd.setObject(9, empId);
                        upd.setObject(10, ctx.getTenantId());
                        upd.executeUpdate();
                    }

                    appendEmploymentEvent(conn, ctx, empId, mapEventType(mappedStatus), eventDate,
                            "{\"status\":\"" + currentStatus + "\"}",
                            "{\"status\":\"" + mappedStatus + "\"}",
                            exitReason != null ? exitReason : "HRM-07 exit handoff");
                    recordAudit(conn, ctx, collegeId, "HRM01_HRM07_STATUS_HANDOFF", empId,
                            "{\"from\":\"" + currentStatus + "\",\"to\":\"" + mappedStatus + "\"}");

                    Map<String, Object> out = new LinkedHashMap<String, Object>();
                    out.put("employeeId", empId.toString());
                    out.put("previousStatus", currentStatus);
                    out.put("status", mappedStatus);
                    out.put("expectedExitDate", expectedExitDate == null ? null : expectedExitDate.toString());
                    out.put("dateOfExit", dateOfExit == null ? null : dateOfExit.toString());
                    out.put("exitReason", clearExit ? null : exitReason);
                    return out;
                }
            });
        } catch (ProblemJson.ApiException ex) {
            throw ex;
        } catch (SQLException ex) {
            throw new ProblemJson.ApiException(500, "HRM01_DB_ERROR", "Internal Server Error", "HRM-07 status handoff failed.");
        }
    }

    /**
     * Additive read-only upcoming separations worklist for HRM-07 (US-009).
     */
    public Map<String, Object> listUpcomingSeparationsForHrm07(final Hrm01SecurityContext ctx, final int days) {
        final int lookahead = Math.max(1, Math.min(days, 365));
        try {
            return db.withTenantTransaction(ctx, new Hrm01Database.SqlWork<Map<String, Object>>() {
                @Override
                public Map<String, Object> apply(Connection conn) throws SQLException {
                    List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
                    String sql = "SELECT id, employee_no, college_id, department_id, employment_type, staff_category, status, " +
                            "date_of_joining, probation_end_date, expected_exit_date " +
                            "FROM hrm.employees " +
                            "WHERE tenant_id = ? AND deleted_at IS NULL AND status IN ('ACTIVE','PROBATION') " +
                            "  AND ((probation_end_date IS NOT NULL AND probation_end_date <= CURRENT_DATE + (? || ' days')::interval) " +
                            "    OR (expected_exit_date IS NOT NULL AND expected_exit_date <= CURRENT_DATE + (? || ' days')::interval)) " +
                            "ORDER BY COALESCE(expected_exit_date, probation_end_date) ASC LIMIT 100";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setObject(1, ctx.getTenantId());
                        ps.setInt(2, lookahead);
                        ps.setInt(3, lookahead);
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                Map<String, Object> row = new LinkedHashMap<String, Object>();
                                row.put("employeeId", rs.getObject("id").toString());
                                row.put("employeeNo", rs.getString("employee_no"));
                                row.put("collegeId", rs.getObject("college_id").toString());
                                Object dept = rs.getObject("department_id");
                                row.put("departmentId", dept == null ? null : dept.toString());
                                row.put("employmentType", rs.getString("employment_type"));
                                row.put("staffCategory", rs.getString("staff_category"));
                                row.put("status", rs.getString("status"));
                                Date doj = rs.getDate("date_of_joining");
                                Date prob = rs.getDate("probation_end_date");
                                Date exp = rs.getDate("expected_exit_date");
                                row.put("dateOfJoining", doj == null ? null : doj.toString());
                                row.put("probationEndDate", prob == null ? null : prob.toString());
                                row.put("expectedExitDate", exp == null ? null : exp.toString());
                                items.add(row);
                            }
                        }
                    }
                    Map<String, Object> out = new LinkedHashMap<String, Object>();
                    out.put("days", Integer.valueOf(lookahead));
                    out.put("items", items);
                    out.put("total", Integer.valueOf(items.size()));
                    return out;
                }
            });
        } catch (SQLException ex) {
            throw new ProblemJson.ApiException(500, "HRM01_DB_ERROR", "Internal Server Error", "Upcoming separations lookup failed.");
        }
    }

    private static LocalDate parseIsoDateOptional(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        return LocalDate.parse(raw.trim());
    }

    private void appendEmploymentEvent(Connection conn, Hrm01SecurityContext ctx, UUID employeeId, String eventType,
                                       LocalDate eventDate, String fromJson, String toJson, String reason) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.employment_events (tenant_id, employee_id, event_type, event_date, from_value, to_value, reason, created_by) " +
                "VALUES (?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?)")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setObject(2, employeeId);
            ps.setString(3, eventType);
            ps.setDate(4, Date.valueOf(eventDate));
            if (fromJson != null) ps.setString(5, fromJson); else ps.setNull(5, Types.VARCHAR);
            if (toJson != null) ps.setString(6, toJson); else ps.setNull(6, Types.VARCHAR);
            ps.setString(7, reason);
            ps.setObject(8, ctx.getUserId());
            ps.executeUpdate();
        }
    }

    private UUID createChangeRequest(Connection conn, Hrm01SecurityContext ctx, UUID employeeId, UUID collegeId,
                                     String requestType, String payloadJson, String reasonCode, String reasonDetail,
                                     LocalDate effDate) throws SQLException {
        UUID crId = UUID.randomUUID();
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.employee_change_requests (id, tenant_id, employee_id, college_id, request_type, payload, reason_code, reason_detail, effective_date, status, requester_id) " +
                "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, 'PENDING', ?)")) {
            ps.setObject(1, crId);
            ps.setObject(2, ctx.getTenantId());
            ps.setObject(3, employeeId);
            ps.setObject(4, collegeId);
            ps.setString(5, requestType);
            ps.setString(6, payloadJson);
            ps.setString(7, reasonCode);
            ps.setString(8, reasonDetail);
            if (effDate != null) ps.setDate(9, Date.valueOf(effDate)); else ps.setNull(9, Types.DATE);
            ps.setObject(10, ctx.getUserId());
            ps.executeUpdate();
        }
        return crId;
    }

    private void recordAudit(Connection conn, Hrm01SecurityContext ctx, UUID collegeId, String action, UUID resourceId, String detailJson) {
        try {
            AuditRecord rec = new AuditRecord.Builder()
                    .tenantId(ctx.getTenantId())
                    .collegeId(collegeId)
                    .action(action)
                    .principalId(ctx.getUserId())
                    .principalType(ctx.getRoleCode())
                    .resourceType("EMPLOYEE")
                    .resourceId(resourceId)
                    .status("SUCCESS")
                    .severity("INFO")
                    .correlationId(ctx.getCorrelationId())
                    .detailJson(detailJson)
                    .build();
            auditRepo.appendAuditEvent(conn, rec);
        } catch (Exception e) {
            logger.warn("Audit emit failed for action={}: {}", action, e.getMessage());
        }
    }

    private Map<String, Object> loadEmployeeFull(Connection conn, UUID tenantId, UUID employeeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT e.id, e.person_id, e.college_id, e.department_id, e.designation_id, e.reporting_manager_id, " +
                "e.employee_no, e.employment_type, e.staff_category, e.date_of_joining, e.confirmation_date, e.probation_end_date, " +
                "e.date_of_exit, e.exit_reason, e.status, e.row_version, " +
                "p.first_name, p.middle_name, p.last_name, p.display_name, p.date_of_birth, p.gender, p.blood_group, " +
                "p.nationality, p.marital_status, p.primary_email, p.primary_phone, " +
                "d.name AS department_name, des.name AS designation_name " +
                "FROM hrm.employees e " +
                "JOIN core.persons p ON p.id = e.person_id " +
                "LEFT JOIN core.departments d ON d.id = e.department_id " +
                "LEFT JOIN hrm.designations des ON des.id = e.designation_id " +
                "WHERE e.id = ? AND e.tenant_id = ? AND e.deleted_at IS NULL")) {
            ps.setObject(1, employeeId);
            ps.setObject(2, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getString("id"));
                m.put("personId", rs.getString("person_id"));
                m.put("employeeNo", rs.getString("employee_no"));
                m.put("displayName", rs.getString("display_name"));
                m.put("status", rs.getString("status"));
                m.put("collegeId", rs.getString("college_id"));
                m.put("departmentId", rs.getString("department_id"));
                m.put("departmentName", rs.getString("department_name"));
                m.put("designationId", rs.getString("designation_id"));
                m.put("designationName", rs.getString("designation_name"));
                m.put("reportingManagerId", rs.getString("reporting_manager_id"));
                m.put("employmentType", rs.getString("employment_type"));
                m.put("staffCategory", rs.getString("staff_category"));
                m.put("dateOfJoining", rs.getString("date_of_joining"));
                m.put("confirmationDate", rs.getString("confirmation_date"));
                m.put("probationEndDate", rs.getString("probation_end_date"));
                m.put("dateOfExit", rs.getString("date_of_exit"));
                m.put("exitReason", rs.getString("exit_reason"));
                m.put("firstName", rs.getString("first_name"));
                m.put("middleName", rs.getString("middle_name"));
                m.put("lastName", rs.getString("last_name"));
                m.put("dateOfBirth", rs.getString("date_of_birth"));
                m.put("gender", rs.getString("gender"));
                m.put("bloodGroup", rs.getString("blood_group"));
                m.put("nationality", rs.getString("nationality"));
                m.put("maritalStatus", rs.getString("marital_status"));
                m.put("officialEmail", rs.getString("primary_email"));
                m.put("officialPhone", rs.getString("primary_phone"));
                m.put("rowVersion", rs.getInt("row_version"));
                return m;
            }
        }
    }

    private List<Map<String, Object>> loadMaskedIdentifiers(Connection conn, UUID tenantId, UUID personId) throws SQLException {
        List<Map<String, Object>> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, id_type, masked_value, is_verified FROM core.person_identifiers WHERE tenant_id = ? AND person_id = ? AND deleted_at IS NULL")) {
            ps.setObject(1, tenantId);
            ps.setObject(2, personId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getString("id"));
                    m.put("idType", rs.getString("id_type"));
                    m.put("maskedValue", rs.getString("masked_value"));
                    m.put("isVerified", rs.getBoolean("is_verified"));
                    list.add(m);
                }
            }
        }
        return list;
    }

    private boolean isSelfEmployee(Connection conn, Hrm01SecurityContext ctx, UUID employeeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM hrm.employees e JOIN iam.user_profiles up ON up.person_id = e.person_id " +
                "WHERE e.id = ? AND e.tenant_id = ? AND up.id = ? AND e.deleted_at IS NULL AND up.deleted_at IS NULL LIMIT 1")) {
            ps.setObject(1, employeeId);
            ps.setObject(2, ctx.getTenantId());
            ps.setObject(3, ctx.getUserId());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void enforceReadScope(Hrm01SecurityContext ctx, Map<String, Object> row, boolean isSelf) {
        if (ctx.isHrWriter() || ctx.isAuditor() || ctx.isPlatformAdmin() || isSelf) return;
        if (ctx.isFacultyOrSelf()) {
            throw new ProblemJson.ApiException(403, "HRM01_SELF_ONLY", "Forbidden",
                    "Self-service users may only view their own employee record.");
        }
        if (ctx.isHod()) {
            String empDept = (String) row.get("departmentId");
            if (ctx.getDepartmentId() == null || !ctx.getDepartmentId().toString().equals(empDept)) {
                throw new ProblemJson.ApiException(403, "HRM01_HOD_DEPT_SCOPE", "Forbidden",
                        "HOD may only view employees in their own department.");
            }
            return;
        }
        if (ctx.isPrincipal() || ctx.isCollegeAdmin()) {
            String empCollege = (String) row.get("collegeId");
            if (ctx.getCollegeId() != null && !ctx.getCollegeId().toString().equals(empCollege)) {
                throw new ProblemJson.ApiException(403, "HRM01_COLLEGE_SCOPE", "Forbidden",
                        "Caller may only view employees in their assigned college.");
            }
        }
    }

    private Map<String, Object> requireEmployee(Connection conn, UUID tenantId, UUID employeeId) throws SQLException {
        Map<String, Object> row = loadEmployeeFull(conn, tenantId, employeeId);
        if (row == null) throw new ProblemJson.ApiException(404, "HRM01_NOT_FOUND", "Not Found", "Employee not found.");
        return row;
    }

    private void ensureCollegeInTenant(Connection conn, UUID tenantId, UUID collegeId) throws SQLException {
        // Enforced atomically by PostgreSQL composite FK fk_employees_college_id (tenant_id, college_id) -> core.colleges(tenant_id, id)
        if (collegeId == null) {
            throw new ProblemJson.ApiException(422, "HRM01_INVALID_COLLEGE", "Unprocessable Entity", "Invalid collegeId for tenant.");
        }
    }

    private void ensureDepartmentInTenant(Connection conn, UUID tenantId, UUID departmentId) throws SQLException {
        // Enforced atomically by PostgreSQL composite FK fk_employees_department_id (tenant_id, department_id) -> core.departments(tenant_id, id)
    }

    private Map<String, Object> findIdempotency(Connection conn, UUID tenantId, String key, String method, String path) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT response_body::text AS body FROM hrm.employee_idempotency_keys " +
                "WHERE tenant_id = ? AND idempotency_key = ? AND request_method = ? AND request_path = ? LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setString(2, key);
            ps.setString(3, method);
            ps.setString(4, path);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return JsonUtil.parseObject(rs.getString("body"));
            }
        }
        return null;
    }

    private void saveIdempotency(Connection conn, Hrm01SecurityContext ctx, String key, String method, String path,
                                 String reqJson, int status, Map<String, Object> resp) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO hrm.employee_idempotency_keys (tenant_id, idempotency_key, actor_id, request_method, request_path, request_hash, response_status, response_body) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb) ON CONFLICT DO NOTHING")) {
            ps.setObject(1, ctx.getTenantId());
            ps.setString(2, key);
            ps.setObject(3, ctx.getUserId());
            ps.setString(4, method);
            ps.setString(5, path);
            ps.setString(6, bytesToHex(sha256Bytes(reqJson)));
            ps.setInt(7, status);
            ps.setString(8, JsonUtil.toJson(resp));
            ps.executeUpdate();
        }
    }

    private static void requireHrWriter(Hrm01SecurityContext ctx, String msg) {
        if (!ctx.isHrWriter()) {
            throw new ProblemJson.ApiException(403, "HRM01_FORBIDDEN", "Forbidden", msg);
        }
    }

    private static String requireNonBlank(String val, String field) {
        if (val == null || val.trim().isEmpty()) {
            throw new ProblemJson.ApiException(422, "HRM01_VALIDATION_ERROR", "Unprocessable Entity", field + " is required.");
        }
        return val.trim();
    }

    private static String firstNonBlank(String a, String b) {
        return (a != null && !a.trim().isEmpty()) ? a.trim() : b;
    }

    private static UUID parseOptionalUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try { return UUID.fromString(raw.trim()); } catch (IllegalArgumentException e) {
            throw new ProblemJson.ApiException(422, "HRM01_INVALID_UUID", "Unprocessable Entity", "Invalid UUID: " + raw);
        }
    }

    private static UUID parseUuidOr(String raw, UUID fallback) {
        return (raw == null || raw.trim().isEmpty()) ? fallback : parseOptionalUuid(raw);
    }

    private static byte[] sha256Bytes(String input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest((input != null ? input : "").getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
