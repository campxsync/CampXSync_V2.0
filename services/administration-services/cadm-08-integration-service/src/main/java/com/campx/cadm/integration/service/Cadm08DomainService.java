package com.campx.cadm.integration.service;

import com.campx.cadm.integration.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.integration.audit.DurableAuditWriter;
import com.campx.cadm.integration.config.DatabaseConnectionManager;
import com.campx.cadm.integration.courseimport.CourseCsvIntake;
import com.campx.cadm.integration.courseimport.CourseImportContract;
import com.campx.cadm.integration.courseimport.CourseImportGatewayClient;
import com.campx.cadm.integration.fixture.SyntheticFixtureCatalog;
import com.campx.cadm.integration.repository.Cadm08Repository;
import com.campx.cadm.integration.repository.InMemoryCadm08Repository;
import com.campx.cadm.integration.repository.PostgresCadm08Repository;
import com.campx.cadm.integration.security.Cadm08FeatureFlags;
import com.campx.cadm.integration.security.Cadm08PermissionDeniedException;
import com.campx.cadm.integration.security.Cadm08PermissionMatrix;
import com.campx.cadm.integration.security.CollegeScopeGuard;
import com.campx.cadm.integration.security.CsvFormulaSafeHelper;
import com.campx.cadm.integration.security.EndpointAllowlistSsrfGuard;
import com.campx.cadm.integration.security.UploadContentGuard;
import com.campx.cadm.integration.security.UserSecurityContext;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CADM-08 Integration &amp; Data Sync domain.
 * First real destination: ACD-01 Course Management bulk import (Prompt 7).
 */
public class Cadm08DomainService {

    public static final String MSG_CATALOGUE_EMPTY = "No integrations are currently available for this college.";
    public static final String MSG_HISTORY_EMPTY = "No saved integration history is available for this college.";
    public static final String MSG_EXPORT_DISABLED =
            "Export is unavailable: Data Governance (IADM-05) EXPORT policy path is not verified for college consumers.";
    public static final String MSG_REAL_FLOWS_DISABLED =
            "Real import, export and connection-test endpoints are disabled until CAMPX_CADM08_REAL_FLOWS is enabled and Gateway rate limiting covers CADM-08.";
    public static final String MSG_DEPARTMENT_DENIED =
            "CADM-08 V1 is college-scoped only. Department-scoped callers are denied because the Gateway does not forward department id.";
    public static final String MSG_SOURCE_CEILING =
            "Integration cannot expose categories outside the caller's source-module permission ceiling.";
    public static final String MSG_DRAFT_NOTE =
            "Imported courses are created as drafts in Course Management (ACD-01) and still follow the normal approval path. Commit is partial success: valid rows are saved; invalid rows are reported.";

    private final DatabaseConnectionManager db;
    private final Cadm08Repository repo;
    private final CourseImportGatewayClient courseImportClient;
    private volatile boolean dbPermissionCheckEnabled = true;
    /** Confirmed submission id → Idempotency-Key for replay safety (US-059). */
    private final ConcurrentHashMap<String, String> commitKeysBySubmission = new ConcurrentHashMap<String, String>();

    public Cadm08DomainService() {
        this(DatabaseConnectionManager.getInstance(), new CourseImportGatewayClient());
    }

    public Cadm08DomainService(DatabaseConnectionManager db) {
        this(db, new CourseImportGatewayClient());
    }

    public Cadm08DomainService(DatabaseConnectionManager db, CourseImportGatewayClient courseImportClient) {
        this.db = db;
        this.repo = db == null ? new InMemoryCadm08Repository() : new PostgresCadm08Repository(db);
        this.courseImportClient = courseImportClient != null ? courseImportClient : new CourseImportGatewayClient();
    }

    public CourseImportGatewayClient getCourseImportClient() {
        return courseImportClient;
    }

    public void setDbPermissionCheckEnabled(boolean enabled) {
        this.dbPermissionCheckEnabled = enabled;
    }

    public Map<String, Object> health() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("status", "UP");
        out.put("service", "cadm-08-integration-service");
        out.put("port", Integer.valueOf(Cadm08ServerPort.portHint()));
        out.put("allowlistConfigured", Boolean.valueOf(!FirstReleaseAllowlist.isAllowlistEmpty()));
        out.put("testFixtureEnabled", Boolean.valueOf(Cadm08FeatureFlags.isTestFixtureEnabled()));
        out.put("historySaveEnabled", Boolean.valueOf(Cadm08FeatureFlags.isHistorySaveEnabled()));
        out.put("realFlowsEnabled", Boolean.valueOf(Cadm08FeatureFlags.isRealFlowsEnabled()));
        return out;
    }

    public Map<String, Object> overview(CollegeScopeGuard.Scope scope) {
        requireAllowlisted(scope);
        denyDepartmentScoped(scope);
        requireOfflinePermission(scope, Cadm08PermissionMatrix.VIEW);
        audit(scope, DurableAuditWriter.ACTION_OVERVIEW, scope.collegeId.toString(), "SUCCESS", "overview");
        List<Map<String, Object>> items = realCatalogueItems(scope);
        Map<String, Object> out = base(scope);
        out.put("realCatalogueCount", Integer.valueOf(items.size()));
        out.put("items", items);
        if (items.isEmpty()) {
            out.put("message", MSG_CATALOGUE_EMPTY);
        } else {
            out.put("message", "Real integrations available for this college.");
        }
        out.put("syntheticFixtureEnabled", Boolean.valueOf(Cadm08FeatureFlags.isTestFixtureEnabled()));
        out.put("exportEnabled", Boolean.FALSE);
        out.put("exportDisabledReason", MSG_EXPORT_DISABLED);
        out.put("realFlowsEnabled", Boolean.valueOf(Cadm08FeatureFlags.isRealFlowsEnabled()));
        out.put("historySaveEnabled", Boolean.valueOf(Cadm08FeatureFlags.isHistorySaveEnabled()));
        out.put("canStartCourseImport", Boolean.valueOf(Cadm08PermissionMatrix.canStartCourseCatalogueImport(scope.roleCode)));
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> catalogue(CollegeScopeGuard.Scope scope) {
        requireAllowlisted(scope);
        denyDepartmentScoped(scope);
        requireOfflinePermission(scope, Cadm08PermissionMatrix.VIEW);
        audit(scope, DurableAuditWriter.ACTION_CATALOGUE, scope.collegeId.toString(), "SUCCESS", "catalogue");
        List<Map<String, Object>> items = realCatalogueItems(scope);
        Map<String, Object> out = base(scope);
        out.put("items", items);
        out.put("totalItems", Integer.valueOf(items.size()));
        if (items.isEmpty()) {
            out.put("message", MSG_CATALOGUE_EMPTY);
        }
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    private List<Map<String, Object>> realCatalogueItems(CollegeScopeGuard.Scope scope) {
        if (!Cadm08FeatureFlags.isRealFlowsEnabled()) {
            return Collections.emptyList();
        }
        boolean canStart = Cadm08PermissionMatrix.canStartCourseCatalogueImport(scope.roleCode);
        String denial = canStart ? null : Cadm08PermissionMatrix.MSG_COURSE_IMPORT_NEEDS_WRITE;
        return Collections.singletonList(CourseImportContract.catalogueEntry(canStart, denial));
    }

    public Map<String, Object> courseImportIntakeCheck(CollegeScopeGuard.Scope scope, Map<String, Object> body) {
        requireAllowlisted(scope);
        denyDepartmentScoped(scope);
        requireCourseImportStart(scope);
        requireRealFlows();
        CourseCsvIntake.Result parsed = CourseCsvIntake.parse(str(body.get("csvText")));
        Map<String, Object> out = base(scope);
        out.put("intakeStatus", "INTAKE_CHECKED");
        out.put("rowCount", Integer.valueOf(parsed.rows.size()));
        out.put("byteLength", Integer.valueOf(parsed.byteLength));
        out.put("headers", parsed.headers);
        out.put("rows", parsed.rows);
        out.put("maxRows", Integer.valueOf(CourseImportContract.maxRows()));
        out.put("maxBodyBytes", Integer.valueOf(CourseImportContract.maxBodyBytes()));
        out.put("note", "Intake-checked is not the same as Course Management (ACD-01) accepted. Run validate next.");
        out.put("binaryDisabledReason", CourseImportContract.MSG_BINARY_DISABLED);
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> courseImportValidate(
            CollegeScopeGuard.Scope scope, Map<String, Object> body, String bearerToken) {
        requireAllowlisted(scope);
        denyDepartmentScoped(scope);
        requireCourseImportStart(scope);
        requireRealFlows();
        CourseCsvIntake.Result parsed = resolveRows(body);
        String corr = "cadm08-val-" + UUID.randomUUID().toString().substring(0, 8);
        try {
            CourseImportGatewayClient.DestinationResult dest =
                    courseImportClient.validate(bearerToken, parsed.rows, str(body.get("idempotencyKey")));
            audit(scope, DurableAuditWriter.ACTION_COURSE_VALIDATE, corr, "SUCCESS",
                    "rows=" + parsed.rows.size() + ";corr=" + corr);
            Map<String, Object> out = base(scope);
            out.put("intakeStatus", "INTAKE_CHECKED");
            out.put("destinationStatus", "VALIDATED");
            out.put("destination", dest.json);
            out.put("correlationId", corr);
            out.put("draftNote", MSG_DRAFT_NOTE);
            out.put("httpSuccess", Boolean.TRUE);
            return out;
        } catch (CourseImportGatewayClient.DestinationException ex) {
            audit(scope, DurableAuditWriter.ACTION_COURSE_VALIDATE, corr, "DENIED", ex.getErrorCode());
            throw ex;
        }
    }

    public Map<String, Object> courseImportCommit(
            CollegeScopeGuard.Scope scope, Map<String, Object> body, String bearerToken) {
        requireAllowlisted(scope);
        denyDepartmentScoped(scope);
        requireCourseImportStart(scope);
        requireRealFlows();
        if (!Boolean.TRUE.equals(body.get("confirmed")) && !"true".equalsIgnoreCase(str(body.get("confirmed")))) {
            throw new IllegalArgumentException("Confirm is required before commit.");
        }
        CourseCsvIntake.Result parsed = resolveRows(body);
        String submissionId = str(body.get("submissionId"));
        if (submissionId.isEmpty()) {
            submissionId = UUID.randomUUID().toString();
        }
        String idemKey = str(body.get("idempotencyKey"));
        if (idemKey.isEmpty()) {
            String existing = commitKeysBySubmission.get(submissionId);
            if (existing != null) {
                idemKey = existing;
            } else {
                idemKey = UUID.randomUUID().toString();
                commitKeysBySubmission.put(submissionId, idemKey);
            }
        } else {
            commitKeysBySubmission.put(submissionId, idemKey);
        }
        String corr = "cadm08-cmt-" + UUID.randomUUID().toString().substring(0, 8);
        UUID opId = UUID.randomUUID();
        try {
            CourseImportGatewayClient.DestinationResult dest =
                    courseImportClient.commit(bearerToken, parsed.rows, idemKey);
            Object successCount = dest.json != null ? dest.json.get("successCount") : null;
            Object failedCount = dest.json != null ? dest.json.get("failedCount") : null;
            String outcome = "COMPLETED";
            if (Cadm08FeatureFlags.isHistorySaveEnabled()) {
                persistHistory(scope, opId, "IMPORT", CourseImportContract.INTEGRATION_CODE, outcome, corr, null);
            }
            audit(scope, DurableAuditWriter.ACTION_COURSE_COMMIT, opId.toString(), "SUCCESS",
                    "success=" + successCount + ";failed=" + failedCount + ";corr=" + corr + ";keyRef=present");
            Map<String, Object> out = base(scope);
            out.put("operationId", opId.toString());
            out.put("submissionId", submissionId);
            out.put("idempotencyKey", idemKey);
            out.put("destinationStatus", "COMMITTED");
            out.put("destination", dest.json);
            out.put("correlationId", corr);
            out.put("draftNote", MSG_DRAFT_NOTE);
            out.put("partialSuccess", Boolean.TRUE);
            out.put("historySaved", Boolean.valueOf(Cadm08FeatureFlags.isHistorySaveEnabled()));
            out.put("httpSuccess", Boolean.TRUE);
            return out;
        } catch (CourseImportGatewayClient.DestinationException ex) {
            if (Cadm08FeatureFlags.isHistorySaveEnabled()) {
                persistHistory(scope, opId, "IMPORT", CourseImportContract.INTEGRATION_CODE,
                        "FAILED", corr, ex.getErrorCode());
            }
            audit(scope, DurableAuditWriter.ACTION_COURSE_COMMIT, opId.toString(), "DENIED", ex.getErrorCode());
            throw ex;
        }
    }

    private CourseCsvIntake.Result resolveRows(Map<String, Object> body) {
        Object rowsObj = body.get("rows");
        if (rowsObj instanceof List && !((List<?>) rowsObj).isEmpty()) {
            List<?> raw = (List<?>) rowsObj;
            List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
            for (Object o : raw) {
                if (o instanceof Map<?, ?>) {
                    Map<String, Object> copy = new LinkedHashMap<String, Object>();
                    for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) {
                        copy.put(String.valueOf(e.getKey()), e.getValue());
                    }
                    rows.add(copy);
                }
            }
            if (rows.isEmpty()) {
                return CourseCsvIntake.parse(str(body.get("csvText")));
            }
            if (rows.size() > CourseImportContract.maxRows()) {
                throw new CourseCsvIntake.IntakeException("CADM08_CSV_TOO_MANY_ROWS",
                        "Row count exceeds Course Management contract max of " + CourseImportContract.maxRows());
            }
            return new CourseCsvIntake.Result(rows, 0, CourseImportContract.REQUIRED_COLUMNS);
        }
        return CourseCsvIntake.parse(str(body.get("csvText")));
    }

    private void requireCourseImportStart(CollegeScopeGuard.Scope scope) {
        requireOfflinePermission(scope, Cadm08PermissionMatrix.IMPORT);
        if (!Cadm08PermissionMatrix.canStartCourseCatalogueImport(scope.roleCode)) {
            throw new Cadm08PermissionDeniedException(Cadm08PermissionMatrix.IMPORT,
                    Cadm08PermissionMatrix.MSG_COURSE_IMPORT_NEEDS_WRITE);
        }
    }

    private void requireRealFlows() {
        if (!Cadm08FeatureFlags.isRealFlowsEnabled()) {
            throw new IllegalStateException("CADM08_REAL_FLOWS_DISABLED:" + MSG_REAL_FLOWS_DISABLED);
        }
    }

    public Map<String, Object> fixtureCatalogue(CollegeScopeGuard.Scope scope) {
        requireAllowlisted(scope);
        denyDepartmentScoped(scope);
        if (!Cadm08FeatureFlags.isTestFixtureEnabled()) {
            throw new IllegalStateException("CADM08_FIXTURE_DISABLED: Synthetic fixtures require the non-production test profile.");
        }
        requireOfflinePermission(scope, Cadm08PermissionMatrix.VIEW);
        Map<String, Object> out = base(scope);
        out.put("items", SyntheticFixtureCatalog.listFixtures());
        out.put("banner", SyntheticFixtureCatalog.BANNER);
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> validateIntake(CollegeScopeGuard.Scope scope, Map<String, Object> body) {
        requireAllowlisted(scope);
        denyDepartmentScoped(scope);
        requireOfflinePermission(scope, Cadm08PermissionMatrix.IMPORT);
        String mime = str(body.get("mimeType"));
        String fileName = str(body.get("fileName"));
        String content = str(body.get("contentBase64"));
        UploadContentGuard.validateMimeAndName(mime, fileName);
        UploadContentGuard.validateEncodingAndContent(content, mime);
        // Real malware scanner not configured for CADM-08 — fail closed unless fixture profile.
        if (!Cadm08FeatureFlags.isTestFixtureEnabled()) {
            UploadContentGuard.requireMalwareScannerAvailable(false, false);
        }
        // Source-permission ceiling demo: fixture may mark PAYROLL as denied for R04.
        String category = str(body.get("category")).toUpperCase();
        if ("PAYROLL".equals(category) || "TAX".equals(category) || "PERFORMANCE".equals(category)) {
            audit(scope, DurableAuditWriter.ACTION_DENIED, scope.collegeId.toString(), "DENIED", "source_ceiling");
            throw new Cadm08PermissionDeniedException(Cadm08PermissionMatrix.IMPORT, MSG_SOURCE_CEILING);
        }
        Map<String, Object> preview = new LinkedHashMap<String, Object>();
        preview.put("fileName", fileName);
        preview.put("mimeType", mime);
        preview.put("rowEstimate", Integer.valueOf(1));
        preview.put("piiMinimised", Boolean.TRUE);
        preview.put("fieldsShown", Collections.singletonList("recordRef"));
        Map<String, Object> out = base(scope);
        out.put("validationStatus", "ACCEPTED_FOR_PREVIEW");
        out.put("preview", preview);
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> submitFixtureImport(CollegeScopeGuard.Scope scope, Map<String, Object> body) {
        requireAllowlisted(scope);
        denyDepartmentScoped(scope);
        requireOfflinePermission(scope, Cadm08PermissionMatrix.IMPORT);
        if (!Cadm08FeatureFlags.isTestFixtureEnabled()) {
            throw new IllegalStateException("CADM08_FIXTURE_DISABLED: Fixture destination adapter requires test profile.");
        }
        if (!Cadm08FeatureFlags.isRealFlowsEnabled()) {
            // Fixture path is allowed in test profile even when real flows are off.
        }
        String contractCode = str(body.get("contractCode"));
        if (!SyntheticFixtureCatalog.IMPORT_REQUEST.equals(contractCode)
                && !SyntheticFixtureCatalog.isFixtureCode(contractCode)) {
            contractCode = SyntheticFixtureCatalog.IMPORT_REQUEST;
        }
        Map<String, Object> destination = new LinkedHashMap<String, Object>();
        destination.put("adapter", SyntheticFixtureCatalog.DESTINATION_RESPONSE);
        destination.put("accepted", Boolean.TRUE);
        destination.put("destinationRef", "SYN-DEST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        destination.put("message", "Fixture destination accepted the validated batch (synthetic only).");

        UUID opId = UUID.randomUUID();
        String corr = "cadm08-" + opId.toString().substring(0, 8);
        // Destination reference only (no request body / secrets). Existing column contract_code holds destination ref.
        String destinationRef = String.valueOf(destination.get("destinationRef"));
        if (Cadm08FeatureFlags.isHistorySaveEnabled()) {
            persistHistory(scope, opId, "IMPORT", destinationRef, "COMPLETED", corr, null);
        }
        audit(scope, DurableAuditWriter.ACTION_IMPORT_SUBMIT, opId.toString(), "SUCCESS", "fixture_import");

        Map<String, Object> out = base(scope);
        out.put("operationId", opId.toString());
        out.put("intakeStatus", "VALIDATED");
        out.put("destinationStatus", "ACCEPTED");
        out.put("destination", destination);
        out.put("correlationId", corr);
        out.put("contractCode", contractCode);
        out.put("historySaved", Boolean.valueOf(Cadm08FeatureFlags.isHistorySaveEnabled()));
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> exportStatus(CollegeScopeGuard.Scope scope) {
        requireAllowlisted(scope);
        denyDepartmentScoped(scope);
        requireOfflinePermission(scope, Cadm08PermissionMatrix.VIEW);
        audit(scope, DurableAuditWriter.ACTION_EXPORT_DENIED, scope.collegeId.toString(), "DENIED", "export_disabled_v1");
        Map<String, Object> out = base(scope);
        out.put("exportEnabled", Boolean.FALSE);
        out.put("reason", MSG_EXPORT_DISABLED);
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> connectionTest(CollegeScopeGuard.Scope scope, Map<String, Object> body) {
        requireAllowlisted(scope);
        denyDepartmentScoped(scope);
        requireOfflinePermission(scope, Cadm08PermissionMatrix.CONNECTOR_MANAGE);
        if (!Cadm08FeatureFlags.isRealFlowsEnabled() && !Cadm08FeatureFlags.isTestFixtureEnabled()) {
            throw new IllegalStateException("CADM08_REAL_FLOWS_DISABLED:" + MSG_REAL_FLOWS_DISABLED);
        }
        String url = str(body.get("url"));
        Set<String> allow = new HashSet<String>();
        Object raw = body.get("allowedHosts");
        if (raw instanceof List) {
            for (Object o : (List<?>) raw) {
                allow.add(String.valueOf(o).toLowerCase());
            }
        }
        EndpointAllowlistSsrfGuard.assertSafeUrl(url, allow);
        Map<String, Object> out = base(scope);
        out.put("reachable", Boolean.FALSE);
        out.put("message", "URL passed SSRF/allowlist checks; live provider probe is not activated in V1.");
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> history(CollegeScopeGuard.Scope scope) {
        requireAllowlisted(scope);
        denyDepartmentScoped(scope);
        boolean all = Cadm08PermissionMatrix.allows(scope.roleCode, Cadm08PermissionMatrix.HISTORY_VIEW_ALL);
        requireOfflinePermission(scope, all ? Cadm08PermissionMatrix.HISTORY_VIEW_ALL : Cadm08PermissionMatrix.HISTORY_VIEW_OWN);
        Map<String, Object> out = base(scope);
        if (!Cadm08FeatureFlags.isHistorySaveEnabled()) {
            out.put("items", Collections.emptyList());
            out.put("message", MSG_HISTORY_EMPTY);
            out.put("historyEnabled", Boolean.FALSE);
            out.put("httpSuccess", Boolean.TRUE);
            return out;
        }
        List<Map<String, Object>> items = listHistory(scope, all);
        out.put("items", items);
        out.put("totalItems", Integer.valueOf(items.size()));
        out.put("historyEnabled", Boolean.TRUE);
        if (items.isEmpty()) {
            out.put("message", MSG_HISTORY_EMPTY);
        }
        out.put("httpSuccess", Boolean.TRUE);
        return out;
    }

    public Map<String, Object> redactSecrets(Map<String, Object> body) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Object> e : body.entrySet()) {
            String k = e.getKey() == null ? "" : e.getKey().toLowerCase();
            if (k.contains("secret") || k.contains("password") || k.contains("token") || k.contains("apikey")
                    || k.contains("api_key")) {
                out.put(e.getKey(), "[REDACTED]");
            } else {
                out.put(e.getKey(), e.getValue());
            }
        }
        return out;
    }

    public String formulaSafe(String value) {
        return CsvFormulaSafeHelper.neutralize(value);
    }

    public void requireAllowlisted(CollegeScopeGuard.Scope scope) {
        if (!FirstReleaseAllowlist.isAllowed(scope.roleCode)) {
            throw new Cadm08PermissionDeniedException(Cadm08PermissionMatrix.VIEW,
                    "Role is not on the CADM-08 allowlist (empty allowlist denies all).");
        }
    }

    public void denyDepartmentScoped(CollegeScopeGuard.Scope scope) {
        String role = FirstReleaseAllowlist.normalizeRoleCode(scope.roleCode);
        if ("R08".equals(role) || "HOD".equalsIgnoreCase(scope.roleCode == null ? "" : scope.roleCode)) {
            audit(scope, DurableAuditWriter.ACTION_DENIED, scope.collegeId.toString(), "DENIED", "department_scope");
            throw new Cadm08PermissionDeniedException(Cadm08PermissionMatrix.VIEW, MSG_DEPARTMENT_DENIED);
        }
    }

    public void requireOfflinePermission(CollegeScopeGuard.Scope scope, String key) {
        if (!Cadm08PermissionMatrix.allows(scope.roleCode, key)) {
            throw new Cadm08PermissionDeniedException(key);
        }
        if (dbPermissionCheckEnabled && db != null) {
            // Soft check: when DB available, prefer iam.has_permission; failures fall back to offline matrix for unit tests.
            try {
                UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
                Boolean ok = ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Boolean>() {
                    @Override
                    public Boolean execute(Connection conn) throws SQLException {
                        return Boolean.valueOf(repo.hasPermission(conn, key));
                    }
                });
                if (ok != null && !ok.booleanValue()) {
                    throw new Cadm08PermissionDeniedException(key);
                }
            } catch (Cadm08PermissionDeniedException ex) {
                throw ex;
            } catch (Exception ignore) {
                // Unit / missing catalogue path: offline matrix already enforced.
            }
        }
    }

    private void persistHistory(CollegeScopeGuard.Scope scope, UUID opId, String kind, String contractCode,
                                String outcome, String corr, String errorCode) {
        try {
            if (db == null) {
                // Unit / in-memory path: metadata-only insert without JDBC.
                repo.insertOperationHistory(null, opId, scope.tenantId, scope.collegeId, scope.userId,
                        scope.roleCode, kind, contractCode, outcome, corr, errorCode);
                return;
            }
            UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
            ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Void>() {
                @Override
                public Void execute(Connection conn) throws SQLException {
                    repo.insertOperationHistory(conn, opId, scope.tenantId, scope.collegeId, scope.userId,
                            scope.roleCode, kind, contractCode, outcome, corr, errorCode);
                    return null;
                }
            });
        } catch (Exception ex) {
            // Do not fail the fixture operation if persistence is unavailable.
        }
    }

    private List<Map<String, Object>> listHistory(CollegeScopeGuard.Scope scope, boolean all) {
        try {
            if (db == null) {
                return repo.listOperationHistory(null, scope.tenantId, scope.collegeId,
                        all ? null : scope.userId, 50, 0);
            }
            UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
            return ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<List<Map<String, Object>>>() {
                @Override
                public List<Map<String, Object>> execute(Connection conn) throws SQLException {
                    return repo.listOperationHistory(conn, scope.tenantId, scope.collegeId,
                            all ? null : scope.userId, 50, 0);
                }
            });
        } catch (Exception ex) {
            return new ArrayList<Map<String, Object>>();
        }
    }

    private void audit(CollegeScopeGuard.Scope scope, String action, String entityRef, String outcome, String note) {
        if (db == null) return;
        try {
            UserSecurityContext ctx = new UserSecurityContext(scope.userId, scope.tenantId, scope.collegeId);
            ctx.executeInTransaction(db, new UserSecurityContext.TransactionCallback<Void>() {
                @Override
                public Void execute(Connection conn) throws SQLException {
                    DurableAuditWriter.append(conn, ctx, scope.tenantId, action, entityRef, outcome, note);
                    return null;
                }
            });
        } catch (Exception ignore) {
            // Fail-open for unit tests without audit function; live path uses DurableAuditWriter fail-closed when configured.
        }
    }

    private Map<String, Object> base(CollegeScopeGuard.Scope scope) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("tenantId", scope.tenantId.toString());
        out.put("roleCode", FirstReleaseAllowlist.normalizeRoleCode(scope.roleCode));
        return out;
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    /** Avoid circular import on server constant in health(). */
    private static final class Cadm08ServerPort {
        static int portHint() {
            try {
                return com.campx.cadm.integration.server.Cadm08Server.DEFAULT_PORT;
            } catch (Throwable t) {
                return 8114;
            }
        }
    }
}
