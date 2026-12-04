package com.campx.cadm.reporting.service;

import com.campx.cadm.reporting.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.reporting.audit.DurableAuditWriter;
import com.campx.cadm.reporting.config.DatabaseConnectionManager;
import com.campx.cadm.reporting.security.Cadm06PermissionMatrix;
import com.campx.cadm.reporting.security.CollegeScopeGuard;
import com.campx.cadm.reporting.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

public class Cadm06DomainService {

    private final DatabaseConnectionManager db;
    private volatile boolean dbPermissionCheckEnabled = true;

    public Cadm06DomainService() {
        this(DatabaseConnectionManager.getInstance());
    }

    public Cadm06DomainService(DatabaseConnectionManager db) {
        this.db = db;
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
        out.put("emptyCatalogueMessage", "No reports published for this scope.");
        return out;
    }
}
