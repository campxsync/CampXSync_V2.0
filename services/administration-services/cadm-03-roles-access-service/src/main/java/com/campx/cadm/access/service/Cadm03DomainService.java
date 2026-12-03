package com.campx.cadm.access.service;

import com.campx.cadm.access.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.access.audit.SharedAuditHistoryReader;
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
        out.put("mutations", "S2/S3");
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
        boolean allowlistReady = !FirstReleaseAllowlist.isAllowlistEmpty();
        out.put("assignmentApplyAvailable", Boolean.valueOf(allowlistReady));
        out.put("takesEffectWording", "Assigned — takes effect at next sign-in/refresh for web pages; API gateway identity cache may lag up to about 15 seconds.");
        out.put("legacyV14Isolation", "CADM-03 never calls IADM-03 legacy V1.4 grant apply HTTP routes on port 8101");
        out.put("sharedIamFunctions", "plat.cadm03_assign_role / plat.cadm03_revoke_role");
        out.put("message", allowlistReady
                ? "College roles and access — S2 mutations via shared IAM."
                : "Configure CAMPX_CADM03_ALLOWLIST and apply migration for assign.");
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
        out.put("takesEffectWording", "Assigned — takes effect at next sign-in/refresh for web pages; API gateway identity cache may lag up to about 15 seconds.");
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
        out.put("takesEffectWording", "Assigned — takes effect at next sign-in/refresh for web pages; API gateway identity cache may lag up to about 15 seconds.");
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
        out.put("takesEffectWording", "Assigned — takes effect at next sign-in/refresh for web pages; API gateway identity cache may lag up to about 15 seconds.");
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

    public Map<String, Object> auditTrail(CollegeScopeGuard.Scope scope, String actionPrefix, int limit) {
        requireDbPermission(scope, Cadm03PermissionMatrix.ACCESS_VIEW);
        UserSecurityContext ctx = ctx(scope);
        List<Map<String, Object>> items = ctx.executeInTransaction(db,
                new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
                    @Override
                    public List<Map<String, Object>> execute(java.sql.Connection conn) throws java.sql.SQLException {
                        try {
                            return SharedAuditHistoryReader.listForCollege(
                                    conn, scope.tenantId, scope.collegeId, actionPrefix, limit);
                        } catch (java.sql.SQLException ex) {
                            if (ex.getMessage() != null && ex.getMessage().toLowerCase().contains("audit.events")) {
                                return new ArrayList<Map<String, Object>>();
                            }
                            throw ex;
                        }
                    }
                });
        Map<String, Object> out = withCollegeItems(scope, "audit-trail", items);
        out.put("source", "audit.events (shared audit; CADM03_* prefix)");
        out.put("readOnly", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> accessReview(CollegeScopeGuard.Scope scope, String statusFilter, String roleFilter,
                                            Boolean expiredOnly) {
        requireDbPermission(scope, Cadm03PermissionMatrix.ACCESS_VIEW);
        UserSecurityContext ctx = ctx(scope);
        List<Map<String, Object>> items = ctx.executeInTransaction(db,
                new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
                    @Override
                    public List<Map<String, Object>> execute(java.sql.Connection conn) throws java.sql.SQLException {
                        return repository.listAssignmentsFiltered(
                                conn, scope.collegeId, statusFilter, roleFilter, expiredOnly);
                    }
                });
        Map<String, Object> out = withCollegeItems(scope, "access-review", items);
        out.put("takesEffectWording", "Assigned — takes effect at next sign-in/refresh for web pages; API gateway identity cache may lag up to about 15 seconds.");
        out.put("manualRevokeFromList", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> notificationQueue(CollegeScopeGuard.Scope scope) {
        requireDbPermission(scope, Cadm03PermissionMatrix.ACCESS_VIEW);
        Map<String, Object> overview = overview(scope);
        Map<String, Object> counts = (Map<String, Object>) overview.get("statusCounts");
        List<Map<String, Object>> queue = new ArrayList<Map<String, Object>>();
        if (counts != null) {
            addQueueItem(queue, "AWAITING_APPROVAL", counts.get("AWAITING_APPROVAL"), "Requests awaiting your approval");
            addQueueItem(queue, "PENDING", counts.get("PENDING"), "Open role requests in your college");
            addQueueItem(queue, "UNCONFIRMED", counts.get("UNCONFIRMED"), "Assignments needing confirmation");
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("collection", "notifications");
        out.put("items", queue);
        out.put("inAppOnly", Boolean.TRUE);
        out.put("queueFailureNeverBlocksAssignment", Boolean.TRUE);
        return out;
    }

    private static void addQueueItem(List<Map<String, Object>> queue, String key, Object countObj, String label) {
        int c = countObj instanceof Number ? ((Number) countObj).intValue() : 0;
        if (c <= 0) return;
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        row.put("kind", key);
        row.put("count", Integer.valueOf(c));
        row.put("label", label);
        queue.add(row);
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

  /** US-034 / US-038 — R04 lists college delegations; R31 sees own delegation only. */
    public Map<String, Object> delegations(CollegeScopeGuard.Scope scope) {
        requireDbPermission(scope, Cadm03PermissionMatrix.ACCESS_VIEW);
        UserSecurityContext uctx = ctx(scope);
        UUID delegateFilter = CollegeScopeGuard.isRegistrar(scope.role) ? scope.userId : null;
        List<Map<String, Object>> items = uctx.executeInTransaction(db,
            new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
                @Override
                public List<Map<String, Object>> execute(java.sql.Connection conn)
                        throws java.sql.SQLException {
                    return repository.listDelegations(conn, scope.collegeId, delegateFilter);
                }
            });
        Map<String, Object> out = withCollegeItems(scope, "delegations", items);
        out.put("fixedValidityDays", Integer.valueOf(com.campx.cadm.access.workflow.Cadm03DelegationGuards.FIXED_VALIDITY_DAYS));
        out.put("viewerScope", delegateFilter == null ? "COLLEGE" : "OWN_DELEGATION");
        return out;
    }
}
