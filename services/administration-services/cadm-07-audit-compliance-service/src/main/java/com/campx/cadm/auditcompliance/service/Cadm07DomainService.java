package com.campx.cadm.auditcompliance.service;

import com.campx.cadm.auditcompliance.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.auditcompliance.audit.DurableAuditWriter;
import com.campx.cadm.auditcompliance.config.DatabaseConnectionManager;
import com.campx.cadm.auditcompliance.contract.ContractReadResult;
import com.campx.cadm.auditcompliance.contract.LivePublishedControlReadContract;
import com.campx.cadm.auditcompliance.contract.LiveSharedAuditReadContract;
import com.campx.cadm.auditcompliance.contract.PublishedControlReadContract;
import com.campx.cadm.auditcompliance.contract.SharedAuditReadContract;
import com.campx.cadm.auditcompliance.contract.StubPublishedControlReadContract;
import com.campx.cadm.auditcompliance.contract.StubSharedAuditReadContract;
import com.campx.cadm.auditcompliance.fixture.SyntheticFixtureSource;
import com.campx.cadm.auditcompliance.security.Cadm07PermissionMatrix;
import com.campx.cadm.auditcompliance.security.CollegeScopeGuard;
import com.campx.cadm.auditcompliance.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Cadm07DomainService {

    public static final String MSG_AUDIT_EMPTY = "No audit events match the selected scope and filters.";
    public static final String MSG_AUDIT_UNAVAILABLE = "Audit source unavailable. Try again later.";
    public static final String MSG_CHECKLIST_EMPTY = "No compliance controls published for this college.";
    public static final String MSG_CHECKLIST_UNAVAILABLE = "Control catalogue unavailable.";
    public static final String MSG_HISTORY_NOT_ENABLED = "Compliance Activity History is not enabled.";
    public static final String MSG_GATED_NOT_ENABLED = "Not enabled in constrained V1.";

    public static final int DEFAULT_PAGE_SIZE = 25;
    public static final int MAX_PAGE_SIZE = 100;

    private static final Set<String> REAL_AUDIT_FILTERS = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList(
                    "page", "pageSize", "action", "from", "to",
                    "principalId", "userId", "resourceType", "module", "resourceId", "recordRef",
                    "status", "outcome")));
    private static final Set<String> SYNTH_AUDIT_FILTERS = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList(
                    "page", "pageSize", "action", "from", "to", "scenario",
                    "principalId", "userId", "resourceType", "module", "resourceId", "recordRef",
                    "status", "outcome")));
    private static final Set<String> REAL_CONTROL_FILTERS = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList("page", "pageSize")));
    private static final Set<String> SYNTH_CONTROL_FILTERS = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList("page", "pageSize", "scenario")));
    private static final Set<String> HISTORY_FILTERS = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList("page", "pageSize", "from", "to", "activityCode")));

    private final DatabaseConnectionManager db;
    private final SharedAuditReadContract auditReadContract;
    private final PublishedControlReadContract controlReadContract;
    private final Cadm07WorkflowService workflowService;
    private volatile boolean dbPermissionCheckEnabled = true;

    public Cadm07DomainService() {
        this(DatabaseConnectionManager.getInstance());
    }

    public Cadm07DomainService(DatabaseConnectionManager db) {
        this(db,
                db == null ? StubSharedAuditReadContract.create() : LiveSharedAuditReadContract.create(db),
                db == null ? StubPublishedControlReadContract.create() : LivePublishedControlReadContract.create(db));
    }

    public Cadm07DomainService(DatabaseConnectionManager db, SharedAuditReadContract auditReadContract,
                               PublishedControlReadContract controlReadContract) {
        this.db = db;
        this.auditReadContract = auditReadContract;
        this.controlReadContract = controlReadContract;
        this.workflowService = new Cadm07WorkflowService(db, this);
    }

    public Cadm07WorkflowService workflow() {
        return workflowService;
    }

    public static Set<String> historyFilters() {
        return HISTORY_FILTERS;
    }

    public void setDbPermissionCheckEnabled(boolean enabled) {
        this.dbPermissionCheckEnabled = enabled;
    }

    public Map<String, Object> health() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("status", "UP");
        out.put("service", "cadm-07-audit-compliance-service");
        out.put("port", Integer.valueOf(8113));
        out.put("allowlistConfigured", Boolean.valueOf(!FirstReleaseAllowlist.isAllowlistEmpty()));
        return out;
    }

    public void requireDbPermission(CollegeScopeGuard.Scope scope, final String permissionCode) {
        if (!dbPermissionCheckEnabled || db == null) {
            return;
        }
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Void>() {
            @Override
            public Void execute(Connection conn) throws SQLException {
                ctx.requirePermission(conn, permissionCode);
                return null;
            }
        });
    }

    public void auditAction(
            final CollegeScopeGuard.Scope scope,
            final String action,
            final String entityRef,
            final String outcome,
            final String summaryNote) {
        if (!dbPermissionCheckEnabled || scope == null || scope.tenantId == null || db == null) {
            return;
        }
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
        requireDbPermission(scope, Cadm07PermissionMatrix.VIEW);
        List<String> entries = new ArrayList<String>();
        if (Cadm07PermissionMatrix.allows(scope.roleCode, Cadm07PermissionMatrix.SEARCH)
                || "R04".equals(scope.roleCode) || "R31".equals(scope.roleCode)) {
            entries.add("audit-search");
        }
        if (Cadm07PermissionMatrix.allows(scope.roleCode, Cadm07PermissionMatrix.CHECKLIST_VIEW)
                || "R04".equals(scope.roleCode) || "R31".equals(scope.roleCode)) {
            entries.add("published-control-checklist");
        }
        entries.add("compliance-history");
        entries.add("evidence");
        entries.add("remediation");
        entries.add("investigation-notes");
        entries.add("download-export");

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("service", "CADM-07");
        out.put("collegeId", scope.collegeId.toString());
        out.put("roleCode", scope.roleCode);
        out.put("allowlist", new ArrayList<String>(FirstReleaseAllowlist.effectiveAllowlist()));
        out.put("activeEntryPoints", entries);
        out.put("gatedCapabilities", Collections.emptyList());
        out.put("historyEnabled", Boolean.TRUE);
        out.put("emptyAuditMessage", MSG_AUDIT_EMPTY);
        out.put("unavailableAuditMessage", MSG_AUDIT_UNAVAILABLE);
        out.put("emptyChecklistMessage", MSG_CHECKLIST_EMPTY);
        out.put("unavailableChecklistMessage", MSG_CHECKLIST_UNAVAILABLE);
        out.put("syntheticFixtureEnabled", Boolean.valueOf(SyntheticFixtureSource.isEnabled()));
        out.put("fixtureBanner", SyntheticFixtureSource.BANNER);
        return out;
    }

    public Map<String, Object> searchAudit(CollegeScopeGuard.Scope scope, Map<String, String> queryFilters, boolean syntheticPath) {
        requireDbPermission(scope, Cadm07PermissionMatrix.SEARCH);
        validateFilters(queryFilters, syntheticPath ? SYNTH_AUDIT_FILTERS : REAL_AUDIT_FILTERS);
        Map<String, String> filters = normalizePagingFilters(queryFilters);
        ContractReadResult read = auditReadContract.search(scope, filters, syntheticPath);
        auditAction(scope, DurableAuditWriter.ACTION_SEARCH, scope.collegeId.toString(),
                read.httpSuccess ? "SUCCESS" : "FAILED", syntheticPath ? "synthetic=true" : "synthetic=false");
        return toPagedResponse(scope, filters, read, syntheticPath, MSG_AUDIT_EMPTY);
    }

    public Map<String, Object> getAuditEvent(CollegeScopeGuard.Scope scope, String eventId, boolean syntheticPath) {
        requireDbPermission(scope, Cadm07PermissionMatrix.SEARCH);
        if (syntheticPath && !SyntheticFixtureSource.isEnabled()) {
            throw new IllegalStateException("CADM07_FIXTURE_DISABLED: Synthetic verification profile is not enabled.");
        }
        Map<String, Object> detail = auditReadContract.getEvent(scope, eventId, syntheticPath);
        auditAction(scope, DurableAuditWriter.ACTION_SEARCH, eventId, "SUCCESS", "audit-detail");
        if (!syntheticPath && (detail == null || detail.isEmpty())) {
            Map<String, Object> empty = new LinkedHashMap<String, Object>();
            empty.put("eventId", eventId);
            empty.put("collegeId", scope.collegeId.toString());
            empty.put("message", MSG_AUDIT_EMPTY);
            empty.put("items", Collections.emptyList());
            empty.put("sourceStatus", ContractReadResult.STATUS_EMPTY);
            empty.put("httpSuccess", Boolean.TRUE);
            return empty;
        }
        detail.put("collegeId", scope.collegeId.toString());
        detail.put("httpSuccess", Boolean.TRUE);
        return detail;
    }

    public Map<String, Object> listControls(CollegeScopeGuard.Scope scope, Map<String, String> queryFilters, boolean syntheticPath) {
        requireDbPermission(scope, Cadm07PermissionMatrix.CHECKLIST_VIEW);
        validateFilters(queryFilters, syntheticPath ? SYNTH_CONTROL_FILTERS : REAL_CONTROL_FILTERS);
        Map<String, String> filters = normalizePagingFilters(queryFilters);
        ContractReadResult read = controlReadContract.listControls(scope, filters, syntheticPath);
        auditAction(scope, DurableAuditWriter.ACTION_CHECKLIST_VIEW, scope.collegeId.toString(),
                read.httpSuccess ? "SUCCESS" : "FAILED", syntheticPath ? "synthetic=true" : "synthetic=false");
        return toPagedResponse(scope, filters, read, syntheticPath, MSG_CHECKLIST_EMPTY);
    }

    public Map<String, Object> getControl(CollegeScopeGuard.Scope scope, String controlId, boolean syntheticPath) {
        requireDbPermission(scope, Cadm07PermissionMatrix.CHECKLIST_VIEW);
        if (syntheticPath && !SyntheticFixtureSource.isEnabled()) {
            throw new IllegalStateException("CADM07_FIXTURE_DISABLED: Synthetic verification profile is not enabled.");
        }
        Map<String, Object> detail = controlReadContract.getControl(scope, controlId, syntheticPath);
        auditAction(scope, DurableAuditWriter.ACTION_CHECKLIST_VIEW, controlId, "SUCCESS", "control-detail");
        if (!syntheticPath && (detail == null || detail.isEmpty())) {
            Map<String, Object> empty = new LinkedHashMap<String, Object>();
            empty.put("controlId", controlId);
            empty.put("collegeId", scope.collegeId.toString());
            empty.put("message", MSG_CHECKLIST_EMPTY);
            empty.put("sourceStatus", ContractReadResult.STATUS_EMPTY);
            empty.put("httpSuccess", Boolean.TRUE);
            return empty;
        }
        detail.put("collegeId", scope.collegeId.toString());
        detail.put("httpSuccess", Boolean.TRUE);
        return detail;
    }

    public Map<String, Object> historyDenied(CollegeScopeGuard.Scope scope) {
        requireDbPermission(scope, Cadm07PermissionMatrix.VIEW);
        auditAction(scope, DurableAuditWriter.ACTION_HISTORY_DENIED, scope.collegeId.toString(), "DENIED", "history_disabled_v1");
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("error", "CADM07_HISTORY_DISABLED");
        out.put("message", MSG_HISTORY_NOT_ENABLED);
        return out;
    }

    public Map<String, Object> gatedCapabilityDenied(CollegeScopeGuard.Scope scope, String capability) {
        requireDbPermission(scope, Cadm07PermissionMatrix.VIEW);
        String action = "evidence".equals(capability) || "evidence-review".equals(capability)
                ? DurableAuditWriter.ACTION_EVIDENCE_DENIED
                : DurableAuditWriter.ACTION_EXPORT_DENIED;
        auditAction(scope, action, scope.collegeId.toString(), "DENIED", capability + "_disabled_v1");
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("error", "CADM07_NOT_ENABLED");
        out.put("message", MSG_GATED_NOT_ENABLED);
        out.put("capability", capability);
        return out;
    }

    public Map<String, Object> appendOnlyDenied(CollegeScopeGuard.Scope scope, String eventId, String method) {
        requireDbPermission(scope, Cadm07PermissionMatrix.SEARCH);
        auditAction(scope, DurableAuditWriter.ACTION_APPEND_ONLY_DENIED, eventId, "DENIED", "method=" + method);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("error", "CADM07_APPEND_ONLY");
        out.put("message", "Shared audit events are append-only and cannot be mutated by CADM-07.");
        out.put("eventId", eventId);
        return out;
    }

    public Map<String, Object> departmentScopeDenied(CollegeScopeGuard.Scope scope) {
        auditAction(scope, DurableAuditWriter.ACTION_DEPARTMENT_DENIED, scope.collegeId.toString(), "DENIED", "client_department_rejected");
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("error", "CADM07_DEPARTMENT_SCOPE_DENIED");
        out.put("message", "Department scope cannot be supplied by the client for CADM-07 authorization.");
        return out;
    }

    private Map<String, Object> toPagedResponse(
            CollegeScopeGuard.Scope scope,
            Map<String, String> filters,
            ContractReadResult read,
            boolean syntheticPath,
            String emptyMessage) {
        int page = parseInt(filters.get("page"), 1);
        int pageSize = parseInt(filters.get("pageSize"), DEFAULT_PAGE_SIZE);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("roleCode", scope.roleCode);
        out.put("page", Integer.valueOf(page));
        out.put("pageSize", Integer.valueOf(pageSize));
        out.put("totalItems", Integer.valueOf(read.totalItems));
        out.put("items", read.items);
        out.put("sourceStatus", read.sourceStatus);
        out.put("httpSuccess", Boolean.valueOf(read.httpSuccess));
        out.put("synthetic", Boolean.valueOf(syntheticPath));
        if (read.message != null) {
            out.put("message", read.message);
        } else if (ContractReadResult.STATUS_EMPTY.equals(read.sourceStatus)) {
            out.put("message", emptyMessage);
        }
        if (SyntheticFixtureSource.isEnabled() && syntheticPath) {
            out.put("fixtureBanner", SyntheticFixtureSource.BANNER);
        }
        return out;
    }

    public static void validateFilters(Map<String, String> queryFilters, Set<String> allowed) {
        if (queryFilters == null) return;
        for (String key : queryFilters.keySet()) {
            if (key == null) continue;
            if (!allowed.contains(key)) {
                throw new IllegalArgumentException("CADM07_UNKNOWN_FILTER:Unknown filter parameter: " + key);
            }
        }
    }

    public Map<String, String> normalizePagingFilters(Map<String, String> queryFilters) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        if (queryFilters != null) {
            out.putAll(queryFilters);
        }
        int page = parseInt(out.get("page"), 1);
        int pageSize = parseInt(out.get("pageSize"), DEFAULT_PAGE_SIZE);
        if (page < 1) page = 1;
        if (pageSize < 1) pageSize = DEFAULT_PAGE_SIZE;
        if (pageSize > MAX_PAGE_SIZE) pageSize = MAX_PAGE_SIZE;
        out.put("page", String.valueOf(page));
        out.put("pageSize", String.valueOf(pageSize));
        return out;
    }

    private static Map<String, Object> gatedCapability(String id, String label, String status, String reason) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("id", id);
        m.put("label", label);
        m.put("status", status);
        m.put("reason", reason);
        return m;
    }

    private static int parseInt(String raw, int defaultVal) {
        if (raw == null || raw.trim().isEmpty()) return defaultVal;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }
}