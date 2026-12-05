package com.campx.cadm.reporting.service;

import com.campx.cadm.reporting.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.reporting.audit.DurableAuditWriter;
import com.campx.cadm.reporting.config.DatabaseConnectionManager;
import com.campx.cadm.reporting.fixture.SyntheticStubSource;
import com.campx.cadm.reporting.registry.ApprovedReportRegistry;
import com.campx.cadm.reporting.registry.ParameterValidator;
import com.campx.cadm.reporting.registry.ReportDefinition;
import com.campx.cadm.reporting.repository.Cadm06Repository;
import com.campx.cadm.reporting.repository.InMemoryCadm06Repository;
import com.campx.cadm.reporting.repository.PostgresCadm06Repository;
import com.campx.cadm.reporting.scope.HodDepartmentScopeClient;
import com.campx.cadm.reporting.scope.HttpHodDepartmentScopeClient;
import com.campx.cadm.reporting.security.Cadm06PermissionMatrix;
import com.campx.cadm.reporting.security.CollegeScopeGuard;
import com.campx.cadm.reporting.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Cadm06DomainService {

    public static final String EMPTY_CATALOGUE_MESSAGE = "No reports published for this scope.";
    public static final String DEPARTMENT_SCOPE_SOURCE =
            "GET /api/v1/courses/hod-department-scope (ACD-01; core.departments.head_employee_id → hrm.employees → iam.user_profiles)";
    public static final int DEFAULT_PAGE_SIZE = 25;
    public static final int MAX_PAGE_SIZE = 100;

    private final DatabaseConnectionManager db;
    private final ApprovedReportRegistry registry;
    private final Cadm06Repository repository;
    private final HodDepartmentScopeClient hodDepartmentScopeClient;
    private volatile boolean dbPermissionCheckEnabled = true;

    public Cadm06DomainService() {
        this(DatabaseConnectionManager.getInstance(), new ApprovedReportRegistry(), new PostgresCadm06Repository(),
                new HttpHodDepartmentScopeClient());
    }

    public Cadm06DomainService(DatabaseConnectionManager db) {
        this(db, new ApprovedReportRegistry(), db == null ? new InMemoryCadm06Repository() : new PostgresCadm06Repository(),
                new HttpHodDepartmentScopeClient());
    }

    public Cadm06DomainService(DatabaseConnectionManager db, ApprovedReportRegistry registry) {
        this(db, registry, db == null ? new InMemoryCadm06Repository() : new PostgresCadm06Repository(),
                new HttpHodDepartmentScopeClient());
    }

    public Cadm06DomainService(DatabaseConnectionManager db, ApprovedReportRegistry registry, Cadm06Repository repository) {
        this(db, registry, repository, new HttpHodDepartmentScopeClient());
    }

    public Cadm06DomainService(DatabaseConnectionManager db, ApprovedReportRegistry registry,
                               Cadm06Repository repository, HodDepartmentScopeClient hodDepartmentScopeClient) {
        this.db = db;
        this.registry = registry;
        this.repository = repository;
        this.hodDepartmentScopeClient = hodDepartmentScopeClient == null
                ? new HttpHodDepartmentScopeClient() : hodDepartmentScopeClient;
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

    public Map<String, Object> runApprovedReport(
            CollegeScopeGuard.Scope scope,
            String reportCode,
            Map<String, Object> params,
            Integer requestedPage,
            Integer requestedPageSize,
            String clientDepartmentId,
            String correlationId) {
        requireDbPermission(scope, Cadm06PermissionMatrix.RUN);
        ReportDefinition def = registry.findByCode(reportCode);
        if (def == null || !def.published || def.ownerDisabled) {
            throw new IllegalArgumentException("CADM06_REPORT_NOT_PUBLISHED:Report is not published for this scope.");
        }
        ParameterValidator.validate(def, params);
        if ("R08".equals(scope.roleCode)) {
            // Resolve scope from ACD-01; still no owner-approved source contract for live reports.
            resolveHodDepartmentScopeOrFail(scope, clientDepartmentId);
        }
        throw new IllegalStateException("CADM06_NO_SOURCE_CONTRACT:No approved source contract is configured.");
    }

    public Map<String, Object> runSyntheticReport(
            final CollegeScopeGuard.Scope scope,
            final Map<String, Object> rawParams,
            Integer requestedPage,
            Integer requestedPageSize,
            final String clientDepartmentId,
            final String correlationId) {
        requireDbPermission(scope, Cadm06PermissionMatrix.RUN);
        if (!SyntheticStubSource.isEnabled()) {
            throw new IllegalStateException("CADM06_FIXTURE_DISABLED:Synthetic verification profile is not enabled.");
        }
        ReportDefinition def = SyntheticStubSource.definition();
        Map<String, Object> validated = ParameterValidator.validate(def, rawParams);

        UUID effectiveDeptId = null;
        String scopeType = "COLLEGE";
        if ("R08".equals(scope.roleCode)) {
            effectiveDeptId = resolveHodDepartmentScopeOrFail(scope, clientDepartmentId);
            scopeType = "DEPARTMENT";
        }

        final String scenario = validated.get("scenario") == null ? "SUCCESS" : String.valueOf(validated.get("scenario"));
        final Integer maxRows = validated.get("maxRows") instanceof Integer ? (Integer) validated.get("maxRows") : null;
        final long startNanos = System.nanoTime();
        final UUID deptForHistory = effectiveDeptId;
        final String scopeTypeFinal = scopeType;

        final UUID runId = runWithOptionalDb(scope, new DbWork<UUID>() {
            @Override
            public UUID apply(Connection conn) throws SQLException {
                return repository.insertRunStarted(
                        conn, scope.tenantId, scope.collegeId, deptForHistory,
                        def.code, def.version, scope.userId, scope.roleCode, scopeTypeFinal, correlationId);
            }
        });

        SyntheticStubSource.StubResult result = SyntheticStubSource.execute(
                scope.collegeId, scope.roleCode, effectiveDeptId, scenario, maxRows);
        final long durationMs = Math.max(1L, (System.nanoTime() - startNanos) / 1_000_000L);
        final String errorCode = "COMPLETED".equals(result.runState) ? null
                : ("TIMED_OUT".equals(result.runState) ? "CADM06_TIMED_OUT" : "CADM06_RUN_FAILED");

        runWithOptionalDb(scope, new DbWork<Void>() {
            @Override
            public Void apply(Connection conn) throws SQLException {
                repository.updateRunOutcome(
                        conn, runId, result.runState, result.sourceStatus,
                        Integer.valueOf(result.rows.size()), durationMs, errorCode);
                if (dbPermissionCheckEnabled && conn != null) {
                    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
                    DurableAuditWriter.append(conn, ctx, scope.tenantId,
                            DurableAuditWriter.ACTION_REPORT_RUN, runId.toString(),
                            "COMPLETED".equals(result.runState) ? "SUCCESS" : "FAILED",
                            "report=" + def.code + " state=" + result.runState);
                }
                return null;
            }
        });

        int page = requestedPage == null || requestedPage.intValue() < 1 ? 1 : requestedPage.intValue();
        int pageSize = requestedPageSize == null || requestedPageSize.intValue() < 1
                ? DEFAULT_PAGE_SIZE : Math.min(requestedPageSize.intValue(), MAX_PAGE_SIZE);
        int totalRows = result.rows.size();
        int fromIdx = Math.min((page - 1) * pageSize, totalRows);
        int toIdx = Math.min(fromIdx + pageSize, totalRows);
        List<Map<String, Object>> pageRows = result.rows.subList(fromIdx, toIdx);

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("banner", SyntheticStubSource.BANNER);
        out.put("runId", runId.toString());
        out.put("reportCode", def.code);
        out.put("definitionVersion", def.version);
        out.put("scopeType", scopeType);
        out.put("collegeId", scope.collegeId.toString());
        out.put("departmentId", effectiveDeptId == null ? null : effectiveDeptId.toString());
        if ("R08".equals(scope.roleCode)) {
            out.put("departmentScopeSource", DEPARTMENT_SCOPE_SOURCE);
        }
        out.put("runState", result.runState);
        out.put("sourceStatus", result.sourceStatus);
        out.put("partial", Boolean.valueOf(result.partial));
        out.put("message", result.message);
        out.put("lastRefreshedAt", result.lastRefreshedAt);
        out.put("durationMs", Long.valueOf(durationMs));
        out.put("page", Integer.valueOf(page));
        out.put("pageSize", Integer.valueOf(pageSize));
        out.put("totalRows", Integer.valueOf(totalRows));
        out.put("rows", pageRows);
        out.put("resultsPersisted", Boolean.FALSE);
        return out;
    }

    public Map<String, Object> listHistory(
            final CollegeScopeGuard.Scope scope,
            final String reportCodeFilter,
            final String runStateFilter,
            Integer requestedPage,
            Integer requestedPageSize) {
        boolean canViewAll = "R04".equals(scope.roleCode);
        requireDbPermission(scope, canViewAll ? Cadm06PermissionMatrix.VIEW_HISTORY_ALL : Cadm06PermissionMatrix.VIEW_HISTORY_OWN);

        final int page = requestedPage == null || requestedPage.intValue() < 1 ? 1 : requestedPage.intValue();
        final int pageSize = requestedPageSize == null || requestedPageSize.intValue() < 1
                ? DEFAULT_PAGE_SIZE : Math.min(requestedPageSize.intValue(), MAX_PAGE_SIZE);
        final int offset = (page - 1) * pageSize;
        final UUID ownActor = canViewAll ? null : scope.userId;
        final boolean deptOnly = "R08".equals(scope.roleCode);

        List<Map<String, Object>> items = runWithOptionalDb(scope, new DbWork<List<Map<String, Object>>>() {
            @Override
            public List<Map<String, Object>> apply(Connection conn) throws SQLException {
                return repository.listRunHistory(
                        conn, scope.tenantId, scope.collegeId, ownActor, deptOnly,
                        reportCodeFilter, runStateFilter, pageSize, offset);
            }
        });

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("visibility", canViewAll ? "ALL_COLLEGE_RUNS" : "OWN_RUNS_ONLY");
        out.put("page", Integer.valueOf(page));
        out.put("pageSize", Integer.valueOf(pageSize));
        out.put("items", items);
        out.put("metadataOnly", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> getCatalogue(final CollegeScopeGuard.Scope scope) {
        requireDbPermission(scope, Cadm06PermissionMatrix.MANAGE_COLLEGE_SETTINGS);
        List<Map<String, Object>> settingsRows = loadSettings(scope);
        Map<String, Map<String, Object>> byCode = indexByCode(settingsRows);
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        for (ReportDefinition def : registry.listAll()) {
            if (SyntheticStubSource.REPORT_CODE.equals(def.code)) continue;
            Map<String, Object> row = def.toMetadataMap();
            Map<String, Object> s = byCode.get(def.code);
            // D-04: disabled by default until College Admin enables it
            row.put("enabledForCollege", s == null ? Boolean.FALSE : (Boolean) s.get("enabled"));
            row.put("cardPosition", s == null ? Integer.valueOf(0) : (Integer) s.get("cardPosition"));
            items.add(row);
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("items", items);
        out.put("emptyMessage", items.isEmpty() ? EMPTY_CATALOGUE_MESSAGE : null);
        return out;
    }

    public Map<String, Object> getDashboard(final CollegeScopeGuard.Scope scope) {
        requireDbPermission(scope, Cadm06PermissionMatrix.VIEW);
        List<Map<String, Object>> settingsRows = loadSettings(scope);
        Map<String, Map<String, Object>> byCode = indexByCode(settingsRows);
        List<Map<String, Object>> cards = new ArrayList<Map<String, Object>>();
        for (ReportDefinition def : registry.listAll()) {
            if (SyntheticStubSource.REPORT_CODE.equals(def.code)) continue;
            if (!def.published || def.ownerDisabled) continue;
            if (!def.audienceRoles.contains(scope.roleCode)) continue;
            if ("R08".equals(scope.roleCode) && !def.supportsDepartmentScope) continue;
            Map<String, Object> s = byCode.get(def.code);
            boolean enabled = s != null && Boolean.TRUE.equals(s.get("enabled"));
            if (!enabled) continue;
            Map<String, Object> card = def.toMetadataMap();
            card.put("cardPosition", s.get("cardPosition"));
            cards.add(card);
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("roleCode", scope.roleCode);
        out.put("cards", cards);
        out.put("emptyMessage", cards.isEmpty() ? EMPTY_CATALOGUE_MESSAGE : null);
        return out;
    }

    public Map<String, Object> getReportDetail(final CollegeScopeGuard.Scope scope, String reportCode) {
        requireDbPermission(scope, Cadm06PermissionMatrix.VIEW);
        ReportDefinition def = registry.findByCode(reportCode);
        if (def == null || SyntheticStubSource.REPORT_CODE.equals(def.code) || !def.published || def.ownerDisabled) {
            throw new IllegalArgumentException("CADM06_REPORT_NOT_PUBLISHED:Report is not published for this scope.");
        }
        if (!def.audienceRoles.contains(scope.roleCode) || ("R08".equals(scope.roleCode) && !def.supportsDepartmentScope)) {
            throw new CollegeScopeGuard.ScopeException("CADM06_ROLE_NOT_ALLOWLISTED",
                    "Report is outside your authorized role or department scope.");
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("definition", def.toMetadataMap());
        out.put("parameters", def.parameters.keySet());
        return out;
    }

    public Map<String, Object> setReportEnabled(
            final CollegeScopeGuard.Scope scope,
            final String reportCode,
            final boolean enabled,
            final boolean allowSynthetic) {
        requireDbPermission(scope, Cadm06PermissionMatrix.MANAGE_COLLEGE_SETTINGS);
        boolean isSynthetic = SyntheticStubSource.REPORT_CODE.equals(reportCode);
        if (isSynthetic) {
            if (!allowSynthetic || !SyntheticStubSource.isEnabled()) {
                throw new IllegalArgumentException("CADM06_REPORT_NOT_PUBLISHED:Report is not published for this scope.");
            }
        } else {
            ReportDefinition def = registry.findByCode(reportCode);
            if (def == null || !def.published || def.ownerDisabled) {
                throw new IllegalArgumentException("CADM06_REPORT_NOT_PUBLISHED:Cannot enable an unpublished or owner-disabled report.");
            }
        }
        List<Map<String, Object>> current = loadSettings(scope);
        Map<String, Object> existing = indexByCode(current).get(reportCode);
        final int pos = existing != null && existing.get("cardPosition") instanceof Number
                ? ((Number) existing.get("cardPosition")).intValue() : 0;

        runWithOptionalDb(scope, new DbWork<Void>() {
            @Override
            public Void apply(Connection conn) throws SQLException {
                repository.upsertCollegeSetting(conn, scope.tenantId, scope.collegeId, reportCode, enabled, pos, scope.userId);
                if (dbPermissionCheckEnabled && conn != null) {
                    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
                    DurableAuditWriter.append(conn, ctx, scope.tenantId,
                            DurableAuditWriter.ACTION_SETTINGS_UPDATED, null, "SUCCESS",
                            "report=" + reportCode + " enabled=" + enabled);
                }
                return null;
            }
        });
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("reportCode", reportCode);
        out.put("enabled", Boolean.valueOf(enabled));
        out.put("cardPosition", Integer.valueOf(pos));
        return out;
    }

    public Map<String, Object> updateArrangement(
            final CollegeScopeGuard.Scope scope,
            final String reportCode,
            final int cardPosition,
            final boolean reset) {
        requireDbPermission(scope, Cadm06PermissionMatrix.MANAGE_COLLEGE_SETTINGS);
        runWithOptionalDb(scope, new DbWork<Void>() {
            @Override
            public Void apply(Connection conn) throws SQLException {
                if (reset) {
                    repository.resetArrangement(conn, scope.tenantId, scope.collegeId, scope.userId);
                } else {
                    List<Map<String, Object>> current = repository.listCollegeSettings(conn, scope.tenantId, scope.collegeId);
                    Map<String, Object> existing = indexByCode(current).get(reportCode);
                    boolean enabled = existing != null && Boolean.TRUE.equals(existing.get("enabled"));
                    repository.upsertCollegeSetting(conn, scope.tenantId, scope.collegeId, reportCode, enabled, cardPosition, scope.userId);
                }
                if (dbPermissionCheckEnabled && conn != null) {
                    UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
                    DurableAuditWriter.append(conn, ctx, scope.tenantId,
                            DurableAuditWriter.ACTION_ARRANGEMENT_UPDATED, null, "SUCCESS",
                            reset ? "arrangement_reset" : ("report=" + reportCode + " pos=" + cardPosition));
                }
                return null;
            }
        });
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("reset", Boolean.valueOf(reset));
        out.put("settings", loadSettings(scope));
        return out;
    }

    private List<Map<String, Object>> loadSettings(final CollegeScopeGuard.Scope scope) {
        return runWithOptionalDb(scope, new DbWork<List<Map<String, Object>>>() {
            @Override
            public List<Map<String, Object>> apply(Connection conn) throws SQLException {
                return repository.listCollegeSettings(conn, scope.tenantId, scope.collegeId);
            }
        });
    }

    private static Map<String, Map<String, Object>> indexByCode(List<Map<String, Object>> rows) {
        Map<String, Map<String, Object>> map = new LinkedHashMap<String, Map<String, Object>>();
        for (Map<String, Object> r : rows) {
            map.put(String.valueOf(r.get("reportCode")), r);
        }
        return map;
    }

    /**
     * S4 Export Gate (US-039, US-040):
     * Fixed check order:
     * 1) Explicit cadm06.export permission
     * 2) IADM-05 Data Governance & Privacy policy (no EXPORT policy path in V1 -> fail closed)
     * 3) Source-domain export contract & approved format/size
     * Real outcome in V1 is always denied with a plain reason; no export payload stored.
     */
    public Map<String, Object> requestExport(
            final CollegeScopeGuard.Scope scope,
            final String reportCode,
            final boolean testOnlyPolicyPermitted) {
        // 1. Explicit Export permission
        requireDbPermission(scope, Cadm06PermissionMatrix.EXPORT);

        // 2. IADM-05 policy check & 3. Source-domain export contract (disabled by default in V1)
        final boolean isSynthetic = SyntheticStubSource.REPORT_CODE.equals(reportCode);
        if (!(isSynthetic && SyntheticStubSource.isEnabled() && testOnlyPolicyPermitted)) {
            auditAction(scope, DurableAuditWriter.ACTION_EXPORT_DENIED, null, "DENIED",
                    "report=" + reportCode + " reason=export_disabled_v1");
            throw new CollegeScopeGuard.ScopeException("CADM06_EXPORT_DISABLED",
                    "Export is not permitted in V1: no IADM-05 export policy, file format, or size limit is approved.");
        }

        auditAction(scope, DurableAuditWriter.ACTION_EXPORT_REQUEST, null, "SUCCESS",
                "report=" + reportCode + " testOnlyPolicy=true");
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("reportCode", reportCode);
        out.put("exportPermitted", Boolean.TRUE);
        out.put("testOnly", Boolean.TRUE);
        out.put("payloadPersisted", Boolean.FALSE);
        return out;
    }

    public Map<String, Object> getScheduleStatus(CollegeScopeGuard.Scope scope) {
        requireDbPermission(scope, Cadm06PermissionMatrix.VIEW);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("schedulingEnabled", Boolean.FALSE);
        out.put("message", "Scheduled reports are not enabled.");
        return out;
    }

    /**
     * Resolves HOD scope from ACD-01 using verified identity only.
     * Client-supplied departmentId is compared against that list and never trusted alone.
     * Empty/failed ACD-01 response ⇒ fail closed.
     */
    private UUID resolveHodDepartmentScopeOrFail(CollegeScopeGuard.Scope scope, String clientDepartmentId) {
        List<UUID> trusted = hodDepartmentScopeClient.listDepartmentIds(
                scope.tenantId, scope.collegeId, scope.userId, scope.roleCode);
        if (trusted == null || trusted.isEmpty()) {
            throw new CollegeScopeGuard.ScopeException("CADM06_DEPARTMENT_SCOPE_UNAVAILABLE",
                    "Trusted department scope is not available for Head of Department; report withheld.");
        }
        if (clientDepartmentId != null && !clientDepartmentId.trim().isEmpty()) {
            UUID claimedDept;
            try {
                claimedDept = UUID.fromString(clientDepartmentId.trim());
            } catch (IllegalArgumentException e) {
                throw new CollegeScopeGuard.ScopeException("CADM06_DEPARTMENT_SCOPE_DENIED",
                        "Client-supplied department identifier is invalid.");
            }
            if (!trusted.contains(claimedDept)) {
                throw new CollegeScopeGuard.ScopeException("CADM06_DEPARTMENT_SCOPE_DENIED",
                        "Client-supplied department identifier does not match trusted Head of Department scope.");
            }
            return claimedDept;
        }
        return trusted.get(0);
    }

    private interface DbWork<T> {
        T apply(Connection conn) throws SQLException;
    }

    private <T> T runWithOptionalDb(CollegeScopeGuard.Scope scope, final DbWork<T> work) {
        if (db == null) {
            try {
                return work.apply(null);
            } catch (SQLException ex) {
                throw new IllegalStateException(ex.getMessage(), ex);
            }
        }
        UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
        return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<T>() {
            @Override
            public T execute(Connection conn) throws SQLException {
                return work.apply(conn);
            }
        });
    }
}
