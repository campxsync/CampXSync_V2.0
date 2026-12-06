package com.campx.cadm.directory.service;

import com.campx.cadm.directory.adapter.HodScopeAdapter;
import com.campx.cadm.directory.adapter.HrmSourceAdapter;
import com.campx.cadm.directory.adapter.SourceAdapterException;
import com.campx.cadm.directory.adapter.StudentSourceAdapter;
import com.campx.cadm.directory.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.directory.assignment.HodAssignmentException;
import com.campx.cadm.directory.assignment.HodDepartmentAssignment;
import com.campx.cadm.directory.audit.DurableAuditWriter;
import com.campx.cadm.directory.config.DatabaseConnectionManager;
import com.campx.cadm.directory.repository.PostgresCadm04Repository;
import com.campx.cadm.directory.security.Cadm04PermissionDeniedException;
import com.campx.cadm.directory.security.Cadm04PermissionMatrix;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import com.campx.cadm.directory.security.GatewayHmacVerifier;
import com.campx.cadm.directory.security.UserSecurityContext;
import com.campx.cadm.directory.tier.FieldTierFilter;
import com.campx.cadm.directory.util.SimpleJsonParser;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-04 Domain Service — orchestrates scope, allowlist, field tiers, fail-closed adapters, and audit.
 */
public class Cadm04DomainService {

    public static final int DEFAULT_PAGE_SIZE = 25;
    public static final int MAX_PAGE_SIZE = 100;

    private final DatabaseConnectionManager db;
    private final StudentSourceAdapter studentAdapter;
    private final HrmSourceAdapter hrmAdapter;
    private final HodScopeAdapter hodScopeAdapter;
    private final PostgresCadm04Repository repository;

    public Cadm04DomainService() {
        this(DatabaseConnectionManager.getInstance(),
                new StudentSourceAdapter(),
                new HrmSourceAdapter(),
                new HodScopeAdapter());
    }

    public Cadm04DomainService(
            DatabaseConnectionManager db,
            StudentSourceAdapter studentAdapter,
            HrmSourceAdapter hrmAdapter,
            HodScopeAdapter hodScopeAdapter) {
        this.db = db;
        this.studentAdapter = studentAdapter;
        this.hrmAdapter = hrmAdapter;
        this.hodScopeAdapter = hodScopeAdapter;
        this.repository = new PostgresCadm04Repository(db);
    }

    public CollegeScopeGuard.Scope requireScope(
            GatewayHmacVerifier.VerificationResult auth,
            String clientClaimedCollegeId) {
        return CollegeScopeGuard.resolve(
                auth.getUserId(),
                auth.getTenantId(),
                auth.getCollegeId(),
                auth.getUserRole(),
                clientClaimedCollegeId);
    }

    public void requireDbPermission(CollegeScopeGuard.Scope scope, String permissionCode) {
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Void>() {
            @Override
            public Void execute(Connection conn) throws SQLException {
                ctx.requirePermission(conn, permissionCode);
                return null;
            }
        });
        if (!Cadm04PermissionMatrix.allows(scope.roleCode, permissionCode)) {
            throw new Cadm04PermissionDeniedException(permissionCode);
        }
    }

    public void auditAction(
            CollegeScopeGuard.Scope scope,
            String action,
            String entityRef,
            String outcome,
            String summaryNote) {
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Void>() {
            @Override
            public Void execute(Connection conn) throws SQLException {
                DurableAuditWriter.append(conn, ctx, scope.tenantId, action, entityRef, outcome, summaryNote);
                return null;
            }
        });
    }

    public Map<String, Object> overview(CollegeScopeGuard.Scope scope) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("service", "CADM-04");
        out.put("collegeId", scope.collegeId.toString());
        out.put("roleCode", scope.roleCode);
        out.put("allowlist", new ArrayList<String>(FirstReleaseAllowlist.effectiveAllowlist()));
        out.put("studentSourceStatus", "ACTIVE_ADAPTER_CONFIGURED");
        out.put("hrmSourceStatus", hrmAdapter.isRuntimeAvailable() ? "AVAILABLE" : "HELD_NOT_RUNNING");
        out.put("bulkMaintenanceEnabled", Boolean.FALSE);
        out.put("exportEnabled", Boolean.FALSE);
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> searchStudents(
            CollegeScopeGuard.Scope scope,
            String search,
            String cursor,
            Integer requestedLimit) {
        String trimmed = search == null ? "" : search.trim();
        if (trimmed.length() < 2 || "*".equals(trimmed) || "%".equals(trimmed)) {
            throw new SourceAdapterException("CADM04_SEARCH_CRITERION_REQUIRED", 400,
                    "Enter at least 2 characters to search the directory. Wildcard full-directory scans are not permitted.");
        }
        int limit = requestedLimit == null ? DEFAULT_PAGE_SIZE : Math.max(1, Math.min(requestedLimit.intValue(), MAX_PAGE_SIZE));

        // US-013 / US-014 / F2: HOD scope from CADM-04 authoritative assignment; fail closed
        List<UUID> hodDepartments = null;
        if ("R08".equals(scope.roleCode)) {
            hodDepartments = hodScopeAdapter.resolveHodDepartments(scope);
        }

        // US-015: Faculty has no general student browse; requires assigned-class contract
        if ("R10".equals(scope.roleCode)) {
            Map<String, Object> heldOut = new LinkedHashMap<String, Object>();
            heldOut.put("items", Collections.emptyList());
            heldOut.put("hasMore", Boolean.FALSE);
            heldOut.put("nextCursor", null);
            heldOut.put("limit", Integer.valueOf(limit));
            heldOut.put("sourceLabel", "Student Module");
            heldOut.put("lastRefreshedAt", Instant.now().toString());
            heldOut.put("scopeNotice", "Faculty general student browse is restricted; assigned-classes Academic contract is HELD.");
            return heldOut;
        }

        String rawJson = studentAdapter.searchActiveStudentsRaw(scope, trimmed, cursor, limit);
        Map<String, Object> parsed = SimpleJsonParser.parseObject(rawJson);
        Object rawItemsObj = parsed.get("items");
        List<Map<String, Object>> filteredItems = new ArrayList<Map<String, Object>>();
        String refreshedAt = Instant.now().toString();

        if (rawItemsObj instanceof List<?>) {
            for (Object obj : (List<?>) rawItemsObj) {
                if (!(obj instanceof Map<?, ?>)) continue;
                Map<String, Object> rawItem = (Map<String, Object>) obj;
                // US-020: Active students only
                String status = rawItem.get("status") == null ? "" : String.valueOf(rawItem.get("status"));
                if (!"ACTIVE".equalsIgnoreCase(status)) {
                    continue;
                }
                // College isolation double-check
                Object itemCollege = rawItem.get("collegeId");
                if (itemCollege != null && !scope.collegeId.toString().equalsIgnoreCase(String.valueOf(itemCollege))) {
                    continue;
                }
                // Map student-service fields to CADM-04 canonical field names
                Map<String, Object> normalized = normalizeStudentMap(rawItem, refreshedAt);
                if (hodDepartments != null) {
                    Object deptObj = normalized.get("departmentId");
                    if (deptObj == null || !containsUuid(hodDepartments, String.valueOf(deptObj))) {
                        continue;
                    }
                }
                filteredItems.add(FieldTierFilter.filterStudent(normalized, scope.roleCode, false));
            }
        }

        // Request-level summary audit (never log PII search query)
        auditAction(scope, DurableAuditWriter.ACTION_LIST, scope.collegeId.toString(), "SUCCESS",
                "student_search count=" + filteredItems.size() + " limit=" + limit);

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("items", filteredItems);
        out.put("hasMore", parsed.get("hasMore") != null ? parsed.get("hasMore") : Boolean.FALSE);
        out.put("nextCursor", parsed.get("nextCursor"));
        out.put("limit", Integer.valueOf(limit));
        out.put("sourceLabel", "Student Module");
        out.put("lastRefreshedAt", refreshedAt);
        out.put("readOnly", Boolean.TRUE);
        out.put("exportEnabled", Boolean.FALSE);
        return out;
    }

    public Map<String, Object> getStudentDetail(CollegeScopeGuard.Scope scope, UUID studentId) {
        if ("R10".equals(scope.roleCode)) {
            throw new Cadm04PermissionDeniedException(Cadm04PermissionMatrix.DETAIL_VIEW);
        }
        List<UUID> hodDepartments = null;
        if ("R08".equals(scope.roleCode)) {
            hodDepartments = hodScopeAdapter.resolveHodDepartments(scope);
        }

        // US-007 / US-029: Fail-closed audit BEFORE returning detail
        auditAction(scope, DurableAuditWriter.ACTION_DETAIL, studentId.toString(), "SUCCESS", "student_detail_view");

        String rawJson = studentAdapter.getStudentDetailRaw(scope, studentId);
        Map<String, Object> rawItem = SimpleJsonParser.parseObject(rawJson);
        String status = rawItem.get("status") == null ? "" : String.valueOf(rawItem.get("status"));
        if (!"ACTIVE".equalsIgnoreCase(status)) {
            throw new SourceAdapterException("CADM04_INACTIVE_EXCLUDED", 404,
                    "Only active students are visible in the V1 directory.");
        }
        Object itemCollege = rawItem.get("collegeId");
        if (itemCollege != null && !scope.collegeId.toString().equalsIgnoreCase(String.valueOf(itemCollege))) {
            throw new SourceAdapterException("CADM04_SCOPE_VIOLATION", 403,
                    "Cross-college student detail access is not permitted.");
        }
        String refreshedAt = Instant.now().toString();
        Map<String, Object> normalized = normalizeStudentMap(rawItem, refreshedAt);
        if (hodDepartments != null) {
            Object deptObj = normalized.get("departmentId");
            if (deptObj == null || !containsUuid(hodDepartments, String.valueOf(deptObj))) {
                throw new SourceAdapterException("CADM04_HOD_SCOPE_DENIED", 403,
                        "Student is outside your authorized department scope.");
            }
        }
        Map<String, Object> filtered = FieldTierFilter.filterStudent(normalized, scope.roleCode, true);
        filtered.put("readOnly", Boolean.TRUE);
        filtered.put("t3T4Suppressed", Boolean.TRUE);
        return filtered;
    }

    public Map<String, Object> searchFaculty(CollegeScopeGuard.Scope scope, String search, int limit) {
        hrmAdapter.searchActiveFacultyRaw(scope, search, limit);
        return Collections.emptyMap();
    }

    public Map<String, Object> getFacultyDetail(CollegeScopeGuard.Scope scope, UUID employeeId) {
        hrmAdapter.getFacultyDetailRaw(scope, employeeId);
        return Collections.emptyMap();
    }

    // --- Slice S3: Quality findings, correction referrals, account-link requests, person history ---

    public Map<String, Object> listFindings(CollegeScopeGuard.Scope scope, String statusFilter) {
        List<UUID> hodDepts = "R08".equals(scope.roleCode) ? hodScopeAdapter.resolveHodDepartments(scope) : null;
        List<Map<String, Object>> all = repository.listFindings(scope, statusFilter);
        List<Map<String, Object>> filtered = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> row : all) {
            if (hodDepts != null) {
                Object d = row.get("departmentId");
                if (d == null || !containsUuid(hodDepts, String.valueOf(d))) continue;
            }
            filtered.add(row);
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("items", filtered);
        out.put("autoMergeEnabled", Boolean.FALSE);
        return out;
    }

    public Map<String, Object> createFinding(
            CollegeScopeGuard.Scope scope,
            UUID departmentId,
            String subjectType,
            String subjectRefId,
            String subjectDisplayLabel,
            String findingType,
            String confidence,
            String summary) {
        if ("R08".equals(scope.roleCode)) {
            List<UUID> hodDepts = hodScopeAdapter.resolveHodDepartments(scope);
            if (departmentId == null || !containsUuid(hodDepts, departmentId.toString())) {
                throw new SourceAdapterException("CADM04_HOD_SCOPE_DENIED", 403,
                        "HOD may only raise findings for their authorized department.");
            }
        }
        if (findingType == null || !PostgresCadm04Repository.VALID_FINDING_TYPES.contains(findingType)) {
            throw new SourceAdapterException("CADM04_BAD_REQUEST", 400, "Invalid findingType.");
        }
        if (subjectRefId == null || subjectRefId.trim().isEmpty()) {
            throw new SourceAdapterException("CADM04_BAD_REQUEST", 400, "subjectRefId is required.");
        }
        return repository.createFinding(scope, departmentId,
                subjectType == null ? "STUDENT" : subjectType,
                subjectRefId.trim(), subjectDisplayLabel, findingType, confidence, summary);
    }

    public Map<String, Object> transitionFinding(
            CollegeScopeGuard.Scope scope,
            UUID findingId,
            String nextStatus,
            String routedTo,
            String dismissReason) {
        if ("R08".equals(scope.roleCode)) {
            throw new Cadm04PermissionDeniedException(Cadm04PermissionMatrix.QUALITY_MANAGE);
        }
        return repository.transitionFinding(scope, findingId, nextStatus, routedTo, dismissReason);
    }

    public Map<String, Object> listCorrections(CollegeScopeGuard.Scope scope) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("items", repository.listCorrectionReferrals(scope));
        out.put("sourceIntakeStatus", "HELD_CO_03");
        return out;
    }

    public Map<String, Object> createCorrectionReferral(
            CollegeScopeGuard.Scope scope,
            UUID departmentId,
            String subjectType,
            String sourceRecordRef,
            String sourceOwner,
            String fieldCategory,
            String reason,
            String evidenceRef) {
        if (sourceRecordRef == null || sourceRecordRef.trim().isEmpty() || fieldCategory == null || reason == null) {
            throw new SourceAdapterException("CADM04_BAD_REQUEST", 400,
                    "sourceRecordRef, fieldCategory, and reason are required.");
        }
        return repository.createCorrectionReferral(scope, departmentId,
                subjectType == null ? "STUDENT" : subjectType,
                sourceRecordRef.trim(),
                sourceOwner == null ? "STUDENT_MODULE" : sourceOwner,
                fieldCategory.trim(), reason.trim(), evidenceRef);
    }

    public Map<String, Object> listAccountLinks(CollegeScopeGuard.Scope scope) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("items", repository.listLinkRequests(scope));
        return out;
    }

    public Map<String, Object> createLinkRequest(
            CollegeScopeGuard.Scope scope,
            UUID departmentId,
            String subjectType,
            String personRecordRef,
            String targetAccountRef,
            String reason) {
        if (personRecordRef == null || personRecordRef.trim().isEmpty() || reason == null || reason.trim().isEmpty()) {
            throw new SourceAdapterException("CADM04_BAD_REQUEST", 400, "personRecordRef and reason are required.");
        }
        return repository.createLinkRequest(scope, departmentId,
                subjectType == null ? "STUDENT" : subjectType,
                personRecordRef.trim(), targetAccountRef, reason.trim());
    }

    public Map<String, Object> reviewLinkRequest(
            CollegeScopeGuard.Scope scope,
            UUID requestId,
            String decisionStatus,
            String reviewNote) {
        if (!"APPROVED_FOR_LINK".equals(decisionStatus)
                && !"LINKED_REF_RECORDED".equals(decisionStatus)
                && !"REJECTED".equals(decisionStatus)) {
            throw new SourceAdapterException("CADM04_BAD_REQUEST", 400, "Invalid review decisionStatus.");
        }
        return repository.reviewLinkRequest(scope, requestId, decisionStatus, reviewNote);
    }

    public Map<String, Object> listPersonHistory(CollegeScopeGuard.Scope scope, String subjectRefId) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("items", repository.listPersonHistory(scope, subjectRefId));
        out.put("sharedAuditStore", "audit.events");
        return out;
    }

    private static Map<String, Object> normalizeStudentMap(Map<String, Object> raw, String refreshedAt) {
        Map<String, Object> m = new LinkedHashMap<String, Object>(raw);
        if (raw.containsKey("primaryEmail") && !raw.containsKey("institutionalEmail")) {
            m.put("institutionalEmail", raw.get("primaryEmail"));
        }
        if (raw.containsKey("iamUserId") && !raw.containsKey("personAccountLinkRef")) {
            Object iamId = raw.get("iamUserId");
            m.put("personAccountLinkRef", iamId);
            m.put("linkStatus", iamId != null ? "LINKED" : "UNLINKED");
        } else if (!raw.containsKey("linkStatus")) {
            m.put("linkStatus", "UNLINKED");
        }
        m.put("sourceLabel", "Student Module");
        m.put("lastRefreshedAt", refreshedAt);
        return m;
    }

    private static boolean containsUuid(List<UUID> ids, String candidate) {
        for (UUID id : ids) {
            if (id.toString().equalsIgnoreCase(candidate)) return true;
        }
        return false;
    }

    public StudentSourceAdapter getStudentAdapter() { return studentAdapter; }
    public HrmSourceAdapter getHrmAdapter() { return hrmAdapter; }
    public HodScopeAdapter getHodScopeAdapter() { return hodScopeAdapter; }

    /**
     * F2 consumption contract: resolve authoritative HOD→department assignment for the verified actor.
     * Fail closed on missing / inactive / ambiguous. College admins may inspect own college mapping.
     */
    public Map<String, Object> resolveHodDepartmentScope(CollegeScopeGuard.Scope scope) {
        if (scope == null) {
            throw new HodAssignmentException(HodDepartmentAssignment.Resolution.MISSING);
        }
        String role = scope.roleCode == null ? "" : scope.roleCode.trim().toUpperCase();
        boolean allowed =
                "R08".equals(role) || "HOD".equals(role) || "DEPARTMENT_HEAD".equals(role)
                        || "R04".equals(role) || "COLLEGE_ADMIN".equals(role)
                        || "R01".equals(role) || "SUPER_ADMIN".equals(role)
                        || "PLATFORM_ADMIN".equals(role);
        if (!allowed) {
            throw new Cadm04PermissionDeniedException("cadm04.hod.scope");
        }

        HodDepartmentAssignment assignment = hodScopeAdapter.resolveAssignment(scope);
        if (assignment.getResolution() != HodDepartmentAssignment.Resolution.RESOLVED
                || !assignment.isResolvedExactlyOne()) {
            throw new HodAssignmentException(assignment.getResolution());
        }

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("tenantId", scope.tenantId.toString());
        out.put("collegeId", scope.collegeId.toString());
        out.put("userId", scope.userId.toString());
        List<String> deptIds = new ArrayList<String>();
        for (UUID id : assignment.getActiveDepartmentIds()) {
            deptIds.add(id.toString());
        }
        out.put("departmentIds", deptIds);
        out.put("resolution", assignment.getResolution().name());
        out.put("source",
                "CADM-04; core.departments.head_employee_id → hrm.employees → iam.user_profiles");
        return out;
    }
}
