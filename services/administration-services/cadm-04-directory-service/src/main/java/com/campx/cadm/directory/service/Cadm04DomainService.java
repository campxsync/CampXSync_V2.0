package com.campx.cadm.directory.service;

import com.campx.cadm.directory.adapter.HodScopeAdapter;
import com.campx.cadm.directory.adapter.HrmSourceAdapter;
import com.campx.cadm.directory.adapter.StudentSourceAdapter;
import com.campx.cadm.directory.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.directory.config.DatabaseConnectionManager;
import com.campx.cadm.directory.security.Cadm04PermissionDeniedException;
import com.campx.cadm.directory.security.Cadm04PermissionMatrix;
import com.campx.cadm.directory.security.CollegeScopeGuard;
import com.campx.cadm.directory.security.GatewayHmacVerifier;
import com.campx.cadm.directory.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * CADM-04 Domain Service — orchestrates scope, allowlist, field tiers, and fail-closed source adapters.
 */
public class Cadm04DomainService {

    private final DatabaseConnectionManager db;
    private final StudentSourceAdapter studentAdapter;
    private final HrmSourceAdapter hrmAdapter;
    private final HodScopeAdapter hodScopeAdapter;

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

    public StudentSourceAdapter getStudentAdapter() { return studentAdapter; }
    public HrmSourceAdapter getHrmAdapter() { return hrmAdapter; }
    public HodScopeAdapter getHodScopeAdapter() { return hodScopeAdapter; }
}
