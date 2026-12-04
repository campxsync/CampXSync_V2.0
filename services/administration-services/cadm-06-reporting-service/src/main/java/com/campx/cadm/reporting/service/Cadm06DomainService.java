package com.campx.cadm.reporting.service;

import com.campx.cadm.reporting.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.reporting.audit.DurableAuditWriter;
import com.campx.cadm.reporting.config.DatabaseConnectionManager;
import com.campx.cadm.reporting.fixture.SyntheticStubSource;
import com.campx.cadm.reporting.registry.ApprovedReportRegistry;
import com.campx.cadm.reporting.registry.ReportDefinition;
import com.campx.cadm.reporting.security.Cadm06PermissionMatrix;
import com.campx.cadm.reporting.security.CollegeScopeGuard;
import com.campx.cadm.reporting.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Cadm06DomainService {

    public static final String EMPTY_CATALOGUE_MESSAGE = "No reports published for this scope.";

    private final DatabaseConnectionManager db;
    private final ApprovedReportRegistry registry;
    private volatile boolean dbPermissionCheckEnabled = true;

    public Cadm06DomainService() {
        this(DatabaseConnectionManager.getInstance(), new ApprovedReportRegistry());
    }

    public Cadm06DomainService(DatabaseConnectionManager db) {
        this(db, new ApprovedReportRegistry());
    }

    public Cadm06DomainService(DatabaseConnectionManager db, ApprovedReportRegistry registry) {
        this.db = db;
        this.registry = registry;
    }

    public ApprovedReportRegistry getRegistry() {
        return registry;
    }

    public void setDbPermissionCheckEnabled(boolean enabled) {
        this.dbPermissionCheckEnabled = enabled;
    }

    public Map<String, Object> health() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("status", "UP");
        out.put("service", "cadm-06-reporting-service");
        out.put("port", Integer.valueOf(8112));
        out.put("allowlistConfigured", Boolean.valueOf(!FirstReleaseAllowlist.isAllowlistEmpty()));
        return out;
    }

    public void requireDbPermission(CollegeScopeGuard.Scope scope, final String permissionCode) {
        if (!dbPermissionCheckEnabled) {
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
        if (!dbPermissionCheckEnabled || scope == null || scope.tenantId == null) {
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
        requireDbPermission(scope, Cadm06PermissionMatrix.VIEW);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("service", "CADM-06");
        out.put("collegeId", scope.collegeId.toString());
        out.put("roleCode", scope.roleCode);
        out.put("allowlist", new ArrayList<String>(FirstReleaseAllowlist.effectiveAllowlist()));
        out.put("exportEnabled", Boolean.FALSE);
        out.put("schedulingEnabled", Boolean.FALSE);
        out.put("emptyCatalogueMessage", EMPTY_CATALOGUE_MESSAGE);
        out.put("syntheticFixtureEnabled", Boolean.valueOf(SyntheticStubSource.isEnabled()));
        return out;
    }

    public Map<String, Object> listAvailableReports(CollegeScopeGuard.Scope scope) {
        requireDbPermission(scope, Cadm06PermissionMatrix.VIEW);
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        for (ReportDefinition def : registry.listAll()) {
            if (!def.published || def.ownerDisabled) continue;
            if (!def.audienceRoles.contains(scope.roleCode)) continue;
            if ("R08".equals(scope.roleCode) && !def.supportsDepartmentScope) continue;
            // Note: Synthetic fixture is NEVER included in real available/catalogue list (US-010).
            if (SyntheticStubSource.REPORT_CODE.equals(def.code)) continue;
            items.add(def.toMetadataMap());
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("roleCode", scope.roleCode);
        out.put("items", items);
        out.put("emptyMessage", items.isEmpty() ? EMPTY_CATALOGUE_MESSAGE : null);
        return out;
    }

    public Map<String, Object> syntheticDefinition(CollegeScopeGuard.Scope scope) {
        requireDbPermission(scope, Cadm06PermissionMatrix.VIEW);
        if (!SyntheticStubSource.isEnabled()) {
            throw new IllegalStateException("CADM06_FIXTURE_DISABLED: Synthetic verification profile is not enabled.");
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("banner", SyntheticStubSource.BANNER);
        out.put("definition", SyntheticStubSource.definition().toMetadataMap());
        return out;
    }
}
