package com.campx.cadm.access.service;

import com.campx.cadm.access.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.access.ceiling.CeilingReader;
import com.campx.cadm.access.config.DatabaseConnectionManager;
import com.campx.cadm.access.repository.PostgresCadm03Repository;
import com.campx.cadm.access.security.Cadm03PermissionDeniedException;
import com.campx.cadm.access.security.Cadm03PermissionMatrix;
import com.campx.cadm.access.security.CollegeScopeGuard;
import com.campx.cadm.access.security.GatewayHmacVerifier;
import com.campx.cadm.access.security.UserSecurityContext;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Cadm03DomainService {

    /** Candidate operator roles shown in catalogue (not an assignment authority — B3 allowlist gates availability). */
    private static final String[] CATALOGUE_CANDIDATES = new String[] {
            "R08", "R09", "R10", "R11", "R33", "R34", "R35", "R36", "R39",
            "HOD", "FACULTY", "PROGRAM_COORDINATOR", "SECTION_COORDINATOR",
            "ADMISSIONS_OFFICER", "DEPARTMENT_STAFF", "ACADEMIC_RECORDS_OFFICER",
            "DOCUMENT_VERIFIER", "FACULTY_ADVISOR"
    };

    private final DatabaseConnectionManager db;
    private final PostgresCadm03Repository repository;

    public Cadm03DomainService() {
        this(DatabaseConnectionManager.getInstance(), new PostgresCadm03Repository());
    }

    public Cadm03DomainService(DatabaseConnectionManager db, PostgresCadm03Repository repository) {
        this.db = db;
        this.repository = repository == null ? new PostgresCadm03Repository() : repository;
    }

    public Map<String, Object> health() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("status", "UP");
        out.put("service", "cadm-03-roles-access-service");
        out.put("port", Integer.valueOf(8109));
        out.put("prefix", "/api/v1/cadm/03");
        out.put("schema", "cadm03");
        out.put("mutations", "NOT_IMPLEMENTED");
        return out;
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
        if (scope.tenantId == null || scope.userId == null) {
            throw new Cadm03PermissionDeniedException(permissionCode);
        }
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Void>() {
            @Override
            public Void execute(java.sql.Connection conn) throws java.sql.SQLException {
                ctx.requirePermission(conn, permissionCode);
                return null;
            }
        });
    }

    public Map<String, Object> overview(CollegeScopeGuard.Scope scope) {
        requireDbPermission(scope, Cadm03PermissionMatrix.ACCESS_VIEW);
        UserSecurityContext ctx = ctx(scope);
        Map<String, Object> counts = ctx.executeInTransaction(db,
                new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
                    @Override
                    public Map<String, Object> execute(java.sql.Connection conn) throws java.sql.SQLException {
                        return repository.statusCounts(ctx, conn, scope.collegeId);
                    }
                });
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("service", "cadm-03-roles-access-service");
        out.put("collegeId", scope.collegeId.toString());
        out.put("actorRole", scope.role);
        out.put("ceilingSource", CeilingReader.ceilingSourceNote());
        out.put("ceilingAvailable", Boolean.TRUE);
        out.put("allowlistEmpty", Boolean.valueOf(FirstReleaseAllowlist.isAllowlistEmpty()));
        out.put("effectiveAllowlist", new ArrayList<String>(FirstReleaseAllowlist.effectiveAllowlist()));
        out.put("statusCounts", counts);
        out.put("pendingRequests", counts.get("PENDING"));
        out.put("awaitingApproval", counts.get("AWAITING_APPROVAL"));
        out.put("activeAssignments", counts.get("ACTIVE"));
        out.put("permissionKeys", new ArrayList<String>(Cadm03PermissionMatrix.allKeys()));
        out.put("offlineKeysForRole", new ArrayList<String>(Cadm03PermissionMatrix.keysFor(scope.role)));
        out.put("assignmentApplyAvailable", Boolean.FALSE);
        out.put("takesEffectWording", "Assigned — takes effect at next sign-in/refresh");
        out.put("legacyV14Isolation", "CADM-03 never calls IADM-03 legacy V1.4 grant apply HTTP routes on port 8101");
        out.put("message", "College roles and access — read paths only until shared-IAM apply function lands.");
        return out;
    }

    public Map<String, Object> catalogue(CollegeScopeGuard.Scope scope) {
        requireDbPermission(scope, Cadm03PermissionMatrix.ACCESS_VIEW);
        List<Map<String, Object>> items = buildCatalogue(scope);
        Map<String, Object> out = withCollegeItems(scope, "catalogue", items);
        out.put("ceilingAvailable", Boolean.TRUE);
        out.put("ceilingSource", CeilingReader.ceilingSourceNote());
        out.put("allowlistEmpty", Boolean.valueOf(FirstReleaseAllowlist.isAllowlistEmpty()));
        out.put("readOnly", Boolean.TRUE);
        out.put("takesEffectWording", "Assigned — takes effect at next sign-in/refresh");
        if (FirstReleaseAllowlist.isAllowlistEmpty()) {
            out.put("releaseNote", "First-release allowlist is empty until owner sets B3 — nothing is assignable.");
        }
        return out;
    }

    public Map<String, Object> assignments(CollegeScopeGuard.Scope scope) {
        requireDbPermission(scope, Cadm03PermissionMatrix.ACCESS_VIEW);
        UserSecurityContext ctx = ctx(scope);
        List<Map<String, Object>> items = ctx.executeInTransaction(db,
                new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
                    @Override
                    public List<Map<String, Object>> execute(java.sql.Connection conn) throws java.sql.SQLException {
                        return repository.listAssignments(ctx, conn, scope.collegeId);
                    }
                });
        Map<String, Object> out = withCollegeItems(scope, "assignments", items);
        out.put("takesEffectWording", "Assigned — takes effect at next sign-in/refresh");
        return out;
    }

    public Map<String, Object> assignmentDetail(CollegeScopeGuard.Scope scope, UUID assignmentId) {
        requireDbPermission(scope, Cadm03PermissionMatrix.ACCESS_VIEW);
        UserSecurityContext ctx = ctx(scope);
        Map<String, Object> item = ctx.executeInTransaction(db,
                new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
                    @Override
                    public Map<String, Object> execute(java.sql.Connection conn) throws java.sql.SQLException {
                        return repository.getAssignment(ctx, conn, scope.collegeId, assignmentId);
                    }
                });
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("item", item);
        out.put("takesEffectWording", "Assigned — takes effect at next sign-in/refresh");
        out.put("historyIsWorkflowNotSharedAudit", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> effectiveAccess(CollegeScopeGuard.Scope scope, UUID subjectUserId) {
        requireDbPermission(scope, Cadm03PermissionMatrix.ACCESS_VIEW);
        UserSecurityContext ctx = ctx(scope);
        return ctx.executeInTransaction(db,
                new UserSecurityContext.TransactionCallback<Map<String, Object>>() {
                    @Override
                    public Map<String, Object> execute(java.sql.Connection conn) throws java.sql.SQLException {
                        return repository.effectiveAccess(ctx, conn, scope.collegeId, subjectUserId);
                    }
                });
    }

    private List<Map<String, Object>> buildCatalogue(CollegeScopeGuard.Scope scope) {
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        for (String code : CATALOGUE_CANDIDATES) {
            boolean prohibited = CeilingReader.isProhibitedAssignmentTarget(code);
            boolean inRelease = FirstReleaseAllowlist.wouldPermitAssignment(code);
            boolean assignableByMe = !prohibited && inRelease && isGrantorCapable(scope.role);
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("roleCode", code);
            row.put("displayName", displayName(code));
            row.put("prohibitedByCeiling", Boolean.valueOf(prohibited));
            row.put("availableInReleaseOne", Boolean.valueOf(inRelease));
            row.put("assignableByMe", Boolean.valueOf(assignableByMe));
            row.put("approvalRequired", Boolean.FALSE);
            row.put("approvalRequiredNote", "Approval-required flags not present in IADM-03 ceiling data (TBC / owner B3)");
            items.add(row);
        }
        return items;
    }

    private static boolean isGrantorCapable(String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase();
        return "R04".equals(r) || "COLLEGE_ADMIN".equals(r)
                || "R31".equals(r) || "REGISTRAR".equals(r);
    }

    private static String displayName(String code) {
        if ("R08".equals(code) || "HOD".equals(code)) return "Head of Department";
        if ("R09".equals(code) || "PROGRAM_COORDINATOR".equals(code)) return "Program Coordinator";
        if ("R10".equals(code) || "FACULTY".equals(code)) return "Faculty";
        if ("R11".equals(code) || "SECTION_COORDINATOR".equals(code)) return "Section Coordinator";
        if ("R33".equals(code) || "ADMISSIONS_OFFICER".equals(code)) return "Admissions Officer";
        if ("R34".equals(code) || "DEPARTMENT_STAFF".equals(code)) return "Department Staff";
        if ("R35".equals(code) || "ACADEMIC_RECORDS_OFFICER".equals(code)) return "Academic Records Officer";
        if ("R36".equals(code) || "DOCUMENT_VERIFIER".equals(code)) return "Document Verifier";
        if ("R39".equals(code) || "FACULTY_ADVISOR".equals(code)) return "Faculty Advisor";
        return code;
    }

    private static Map<String, Object> withCollegeItems(
            CollegeScopeGuard.Scope scope, String collection, List<Map<String, Object>> items) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("collection", collection);
        out.put("items", items);
        return out;
    }

    private static UserSecurityContext ctx(CollegeScopeGuard.Scope scope) {
        return new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
    }
}
