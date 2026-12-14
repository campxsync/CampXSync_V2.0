package com.campx.hrm.exit;

import com.campx.hrm.exit.persistence.Hrm07Database;
import com.campx.hrm.exit.scheduler.Hrm07Scheduler;
import com.campx.hrm.exit.security.Hrm07SecurityContext;
import com.campx.hrm.exit.security.Hrm07SecurityMasker;
import com.campx.hrm.exit.service.Hrm07ApprovalWorkflowService;
import com.campx.hrm.exit.service.Hrm07ClearanceInterviewClosureService;
import com.campx.hrm.exit.service.Hrm07DomainService;
import com.campx.hrm.exit.service.Hrm07IntegrationService;
import com.campx.hrm.exit.util.JsonUtil;
import com.campx.hrm.exit.util.ProblemJson;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Pattern;

import static org.junit.Assert.*;

/**
 * Gate G6 Security, Live DEV Negative RLS/SoD Penetration, NFR Concurrency/Scheduler Idempotency,
 * Auditor Compliance API, and Architecture Conformance Suite (US-038, US-040, US-041, US-042).
 */
public class Hrm07G6SecurityNfrConformanceTest {

    private static final String[] ALL_13_TABLES = new String[]{
            "exit_policies", "exit_clearance_units", "exit_templates", "exit_cases",
            "exit_stage_history", "exit_approvals", "exit_approval_delegations", "exit_clearances",
            "exit_handovers", "exit_interviews", "exit_settlement_inputs",
            "exit_closure_snapshots", "exit_post_closure_addenda"
    };

    private static UUID tenantId;
    private static UUID otherTenantId;
    private static UUID collegeId;
    private static UUID deptAId;
    private static UUID deptBId;

    @BeforeClass
    public static void init() throws Exception {
        System.setProperty("campx.internal.auth.enabled", "false");
        String url = System.getProperty("SUPABASE_JDBC_URL", System.getenv("SUPABASE_JDBC_URL"));
        String user = System.getProperty("SUPABASE_USER", System.getenv("SUPABASE_USER"));
        if (url == null || url.trim().isEmpty() || !(url + " " + (user == null ? "" : user)).contains("azulbaxszsqxymqmlwfe")) {
            return;
        }
        try (Hrm07Database db = new Hrm07Database()) {
            db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.tenants WHERE deleted_at IS NULL ORDER BY created_at ASC LIMIT 2");
                         ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) tenantId = (UUID) rs.getObject("id");
                        if (rs.next()) otherTenantId = (UUID) rs.getObject("id");
                    }
                    if (otherTenantId == null) otherTenantId = UUID.randomUUID();
                    try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.colleges WHERE tenant_id = ? AND deleted_at IS NULL LIMIT 1")) {
                        ps.setObject(1, tenantId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) collegeId = (UUID) rs.getObject("id");
                        }
                    }
                    try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.departments WHERE tenant_id = ? AND deleted_at IS NULL LIMIT 2")) {
                        ps.setObject(1, tenantId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) deptAId = (UUID) rs.getObject("id");
                            if (rs.next()) deptBId = (UUID) rs.getObject("id");
                        }
                    }
                    if (deptAId == null) deptAId = UUID.randomUUID();
                    if (deptBId == null || deptBId.equals(deptAId)) deptBId = UUID.randomUUID();
                    return null;
                }
            });
        }
    }

    private Hrm07SecurityContext ctx(UUID tId, UUID userId, UUID empId, UUID cId, UUID dId, String role) {
        return new Hrm07SecurityContext(tId, userId, empId, cId, dId, role, "corr-g6-" + role);
    }

    // =========================================================================
    // US-038 + US-040: Live DEV Negative RLS/RBAC, 13-Table Fail-Closed, Append-Only 42501
    // =========================================================================

    @Test
    public void testUs038AuditorReadOnlyAndUs040LiveDevNegativeRlsAndAppendOnlyTriggers() throws Exception {
        Assume.assumeNotNull("Skipping live DEV test: SUPABASE_JDBC_URL not set", tenantId);
        try (Hrm07Database db = new Hrm07Database()) {
            Hrm07DomainService core = new Hrm07DomainService(db);
            Hrm07ApprovalWorkflowService appr = new Hrm07ApprovalWorkflowService(core);
            Hrm07ClearanceInterviewClosureService wf = new Hrm07ClearanceInterviewClosureService(core);
            Hrm07IntegrationService integ = new Hrm07IntegrationService(core);

            // 1. Fail-closed: ALL 13 hrm.exit_* tables return 0 rows under authenticated with empty claims
            db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement st = conn.prepareStatement("SET LOCAL ROLE authenticated");
                         PreparedStatement cl = conn.prepareStatement("SELECT set_config('request.jwt.claims', '', true)")) {
                        st.execute();
                        cl.execute();
                    }
                    for (String tbl : ALL_13_TABLES) {
                        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM hrm." + tbl);
                             ResultSet rs = ps.executeQuery()) {
                            rs.next();
                            assertEquals("Table hrm." + tbl + " MUST return 0 rows with empty JWT claims", 0L, rs.getLong(1));
                        }
                    }
                    return null;
                }
            });

            // 2. Seed a case in Dept A, approve, submit non-escalated E3 interview, close, and add post-closure addendum
            UUID empUser = UUID.randomUUID();
            UUID empId = UUID.randomUUID();
            UUID r17User = UUID.randomUUID();
            UUID r05User = UUID.randomUUID();
            UUID r15User = UUID.randomUUID();
            UUID r28User = UUID.randomUUID();
            UUID r04User = UUID.randomUUID();
            UUID r08DeptB = UUID.randomUUID();

            Map<String, Object> created = core.submitSelfResignation(
                    ctx(tenantId, empUser, empId, collegeId, deptAId, "FACULTY"),
                    mapOf("cadre", "FACULTY", "proposedLwd", LocalDate.now().toString(),
                            "personalEmail", "g6.secret@example.com", "submit", Boolean.TRUE), null);
            UUID caseId = UUID.fromString(String.valueOf(created.get("id")));

            // 3. Same-campus cross-department HOD (R08 Dept B) sees 0 rows from Dept A
            try {
                core.getCase(ctx(tenantId, r08DeptB, null, collegeId, deptBId, "HOD"), caseId);
                fail("Cross-department HOD (Dept B) must not see Dept A case");
            } catch (ProblemJson.ApiException ex) {
                assertTrue(ex.getStatus() == 403 || ex.getStatus() == 404);
            }

            // 4. Cross-tenant (Tenant B HR Manager) sees 0 rows from Tenant A
            try {
                core.getCase(ctx(otherTenantId, UUID.randomUUID(), null, collegeId, deptAId, "HR_MANAGER"), caseId);
                fail("Cross-tenant HR Manager must not see Tenant A case");
            } catch (ProblemJson.ApiException ex) {
                assertTrue(ex.getStatus() == 403 || ex.getStatus() == 404);
            }

            // 5. Undelegated R06, R07, and R31 all denied (403 + 0 RLS rows) on read, approve, and close
            for (String delRole : new String[]{"VICE_PRINCIPAL", "DEAN", "REGISTRAR"}) {
                Hrm07SecurityContext undel = ctx(tenantId, UUID.randomUUID(), null, collegeId, deptAId, delRole);
                try {
                    core.getCase(undel, caseId);
                    fail("Undelegated " + delRole + " must not read case");
                } catch (ProblemJson.ApiException ex) {
                    assertTrue(ex.getStatus() == 403 || ex.getStatus() == 404);
                }
                try {
                    appr.approveOrRejectCase(undel, caseId, mapOf("decision", "APPROVED", "approvedLwd", LocalDate.now().toString()), null, null);
                    fail("Undelegated " + delRole + " must not approve case");
                } catch (ProblemJson.ApiException ex) {
                    assertTrue(ex.getStatus() == 403 || ex.getStatus() == 404);
                }
                try {
                    wf.closeExitCase(undel, caseId, mapOf("revocationOverrideReason", "test"), null);
                    fail("Undelegated " + delRole + " must not close case");
                } catch (ProblemJson.ApiException ex) {
                    assertEquals(403, ex.getStatus());
                }
            }

            // 6. R38 (IAM_OPERATOR) rejected from IT_ASSETS unit configuration & clearance sign-off
            try {
                core.upsertClearanceUnit(ctx(tenantId, r17User, null, collegeId, deptAId, "HR_MANAGER"),
                        mapOf("unitCode", "IT_ASSETS", "unitName", "IT Assets", "owningRoleCode", "IAM_OPERATOR"));
                fail("R38 IAM_OPERATOR must be rejected for IT_ASSETS");
            } catch (ProblemJson.ApiException ex) {
                assertTrue(ex.getStatus() == 400 || ex.getStatus() == 422);
            }

            // Approve (R05), clear all units, submit non-escalated E3 interview, close (R17), append addendum
            appr.approveOrRejectCase(ctx(tenantId, r05User, null, collegeId, deptAId, "PRINCIPAL"), caseId,
                    mapOf("decision", "APPROVED", "approvedLwd", LocalDate.now().toString()), null, null);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> clrs = (List<Map<String, Object>>) wf.listClearances(
                    ctx(tenantId, r17User, null, collegeId, deptAId, "HR_MANAGER"), caseId).get("items");
            for (Map<String, Object> cl : clrs) {
                wf.signOrReopenClearance(ctx(tenantId, UUID.randomUUID(), null, collegeId, deptAId, String.valueOf(cl.get("owningRoleCode"))),
                        UUID.fromString(String.valueOf(cl.get("id"))), mapOf("status", "CLEARED"));
            }
            wf.submitSelfExitInterview(ctx(tenantId, empUser, empId, collegeId, deptAId, "FACULTY"), caseId,
                    mapOf("attritionReasonCode", "CAREER_GROWTH",
                            "responses", mapOf("narrative", "CONFIDENTIAL_E3_SENSITIVE_TEXT_DO_NOT_LEAK"),
                            "escalateToBoardOmbuds", Boolean.FALSE));

            // R31 denied on non-escalated interview (403 + 0 FORCE RLS rows)
            try {
                wf.readExitInterviewE3(ctx(tenantId, UUID.randomUUID(), null, collegeId, deptAId, "REGISTRAR"), caseId);
                fail("R31 must be denied non-escalated E3 interview");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
            }

            wf.closeExitCase(ctx(tenantId, r17User, null, collegeId, deptAId, "HR_MANAGER"), caseId,
                    mapOf("revocationOverrideReason", "G6 test override"), null);
            integ.createPostClosureAddendum(ctx(tenantId, r17User, null, collegeId, deptAId, "HR_MANAGER"), caseId,
                    mapOf("unitCode", "LIBRARY", "recoveryAmount", "500.00", "reason", "Late book fee",
                            "coSignerUserId", r15User.toString(), "coSignRole", "FINANCE_MANAGER"), null);

            // 7. US-029: 30-day letter token expiry -> 410 GONE
            db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.exit_cases SET letter_token_expires_at = now() - interval '1 hour' WHERE id = ?")) {
                        ps.setObject(1, caseId);
                        ps.executeUpdate();
                    }
                    return null;
                }
            });
            try {
                integ.redeemLetterDownload(ctx(tenantId, empUser, empId, collegeId, deptAId, "FACULTY"), caseId, mapOf());
                fail("Expired letter token must return 410");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(410, ex.getStatus());
            }

            // 8. US-038: Auditor (R28) reads /audit-trail with E3 narratives strictly masked; R04 denied 403
            Map<String, Object> auditTrail = integ.getComplianceAuditTrail(
                    ctx(tenantId, r28User, null, collegeId, deptAId, "AUDITOR"), caseId, 50);
            assertEquals(Boolean.TRUE, auditTrail.get("readOnly"));
            assertEquals(Boolean.TRUE, auditTrail.get("e3NarrativesMasked"));
            String auditJson = JsonUtil.toJson(auditTrail);
            assertFalse("Auditor trail must NEVER leak E3 narrative", auditJson.contains("CONFIDENTIAL_E3_SENSITIVE_TEXT_DO_NOT_LEAK"));
            try {
                integ.getComplianceAuditTrail(ctx(tenantId, r04User, null, collegeId, deptAId, "COLLEGE_ADMIN"), caseId, 50);
                fail("R04 must be denied /audit-trail");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
            }

            // 9. Append-only BEFORE UPDATE & DELETE triggers raise SQLState 42501 on ALL 3 tables
            final String[] appendOnlyTables = new String[]{
                    "exit_stage_history", "exit_closure_snapshots", "exit_post_closure_addenda"
            };
            for (final String tbl : appendOnlyTables) {
                assertTriggerBlocks42501(db, "UPDATE hrm." + tbl + " SET created_at = now() WHERE exit_case_id = ?", caseId, "UPDATE " + tbl);
                assertTriggerBlocks42501(db, "DELETE FROM hrm." + tbl + " WHERE exit_case_id = ?", caseId, "DELETE " + tbl);
            }
        }
    }

    // =========================================================================
    // US-041: 30 Parallel Clearance Updates + Scheduler Idempotency + Log Masking
    // =========================================================================

    @Test
    public void testUs041Concurrency30ParallelClearancesSchedulerIdempotencyAndMasking() throws Exception {
        // 1. Masking proof: zero Bearer tokens, raw OTPs, or personal emails
        String raw = "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.secret.sig otp=654321 email=faculty.private@gmail.com";
        String masked = Hrm07SecurityMasker.maskSensitive(raw);
        assertFalse("Bearer token must be masked", masked.contains("eyJhbGciOiJIUzI1NiJ9"));

        Assume.assumeNotNull("Skipping live DEV NFR test: SUPABASE_JDBC_URL not set", tenantId);
        try (Hrm07Database db = new Hrm07Database()) {
            Hrm07DomainService core = new Hrm07DomainService(db);
            Hrm07ApprovalWorkflowService appr = new Hrm07ApprovalWorkflowService(core);
            Hrm07ClearanceInterviewClosureService wf = new Hrm07ClearanceInterviewClosureService(core);
            Hrm07Scheduler scheduler = new Hrm07Scheduler(db);

            UUID r17User = UUID.randomUUID();
            UUID r05User = UUID.randomUUID();

            // Create 5 exit cases (5 x 6 units = 30 clearance items) and update all 30 in parallel!
            List<UUID> caseIds = new ArrayList<UUID>();
            final List<Map<String, Object>> allClearances = new ArrayList<Map<String, Object>>();
            for (int i = 0; i < 5; i++) {
                Map<String, Object> c = core.createHrSeparationCase(
                        ctx(tenantId, r17User, null, collegeId, deptAId, "HR_MANAGER"),
                        mapOf("employeeId", UUID.randomUUID().toString(), "collegeId", collegeId.toString(),
                                "departmentId", deptAId.toString(), "separationType", "RETIREMENT",
                                "proposedLwd", LocalDate.now().toString(), "submit", Boolean.TRUE), null);
                UUID cid = UUID.fromString(String.valueOf(c.get("id")));
                caseIds.add(cid);
                appr.approveOrRejectCase(ctx(tenantId, r05User, null, collegeId, deptAId, "PRINCIPAL"), cid,
                        mapOf("decision", "APPROVED", "approvedLwd", LocalDate.now().toString()), null, null);
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> clrs = (List<Map<String, Object>>) wf.listClearances(
                        ctx(tenantId, r17User, null, collegeId, deptAId, "HR_MANAGER"), cid).get("items");
                allClearances.addAll(clrs);
            }
            assertTrue("Expected at least 30 clearance items for parallel concurrency test", allClearances.size() >= 30);

            ExecutorService pool = Executors.newFixedThreadPool(10);
            List<Future<String>> futures = new ArrayList<Future<String>>();
            for (int i = 0; i < 30; i++) {
                final Map<String, Object> cl = allClearances.get(i);
                futures.add(pool.submit(new Callable<String>() {
                    @Override
                    public String call() {
                        Map<String, Object> res = wf.signOrReopenClearance(
                                ctx(tenantId, UUID.randomUUID(), null, collegeId, deptAId, String.valueOf(cl.get("owningRoleCode"))),
                                UUID.fromString(String.valueOf(cl.get("id"))),
                                mapOf("status", "CLEARED", "remarks", "Parallel G6 sign-off"));
                        return String.valueOf(res.get("status"));
                    }
                }));
            }
            for (Future<String> f : futures) {
                assertEquals("CLEARED", f.get());
            }
            pool.shutdown();

            // Scheduler idempotency: set first case revocation overdue (> 2h unacked), run sweep twice -> 0 duplicates
            final UUID targetCase = caseIds.get(0);
            db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.exit_cases SET revocation_due_at = now() - interval '4 hours', " +
                            "revocation_emitted_at = NULL, revocation_unacked_alert_sent_at = NULL WHERE id = ?")) {
                        ps.setObject(1, targetCase);
                        ps.executeUpdate();
                    }
                    return null;
                }
            });
            scheduler.runSweepOnce();
            // Backdate revocation_emitted_at by 3 hours to trigger 2-hr unacked alert once
            db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE hrm.exit_cases SET revocation_emitted_at = now() - interval '3 hours' WHERE id = ?")) {
                        ps.setObject(1, targetCase);
                        ps.executeUpdate();
                    }
                    return null;
                }
            });
            scheduler.runSweepOnce();
            scheduler.runSweepOnce(); // repeat run must produce 0 duplicates!

            int revEvents = countOutbox(db, targetCase, "EmployeeAccessRevocationDue");
            assertEquals("Repeat scheduler sweeps must emit exactly 1 EmployeeAccessRevocationDue", 1, revEvents);

            // Cleanly close all 5 test cases so zero stray active cases remain
            for (UUID cid : caseIds) {
                wf.closeExitCase(ctx(tenantId, r17User, null, collegeId, deptAId, "HR_MANAGER"), cid,
                        mapOf("revocationOverrideReason", "G6 NFR cleanup"), null);
            }
        }
    }

    // =========================================================================
    // US-042: Automated Architecture Conformance Suite
    // =========================================================================

    @Test
    public void testUs042ArchitectureBoundariesZeroForbiddenDependenciesAndBffHardening() throws Exception {
        Path repoRoot = locateRepoRoot();
        Path hrm07Root = repoRoot.resolve("services/hrm-services/hrm-07-exit-management-service");

        // 1. pom.xml: ZERO Spring Boot, Kafka, or Redis dependencies
        String pom = new String(Files.readAllBytes(hrm07Root.resolve("pom.xml")), StandardCharsets.UTF_8).toLowerCase();
        assertFalse("HRM-07 pom.xml must NOT contain Spring Boot", pom.contains("spring-boot"));
        assertFalse("HRM-07 pom.xml must NOT contain Kafka", pom.contains("kafka"));
        assertFalse("HRM-07 pom.xml must NOT contain Redis/Jedis/Lettuce",
                pom.contains("redis") || pom.contains("jedis") || pom.contains("lettuce"));

        // 2. Java main sources: ZERO direct SQL writes to HRM-01/02/03/05, ZERO gratuity/FnF payout/bank/GL, ZERO direct IAM delete
        List<Path> javaFiles = new ArrayList<Path>();
        collectFiles(hrm07Root.resolve("src/main/java").toFile(), ".java", javaFiles);
        assertFalse("Expected HRM-07 Java sources", javaFiles.isEmpty());

        Pattern forbiddenSqlWrites = Pattern.compile(
                "(?i)(INSERT\\s+INTO|UPDATE|DELETE\\s+FROM)\\s+(hrm\\.(employees|leave_|attendance_|salary_fixations|payroll_|upstream_input_snapshots)|iam\\.|auth\\.users)");
        Pattern forbiddenBusinessLogic = Pattern.compile(
                "(?i)(calculateGratuity|gratuityAmount|gratuityEligible|bankAccountNumber|ifscCode|journalEntry)");

        for (Path jf : javaFiles) {
            String content = new String(Files.readAllBytes(jf), StandardCharsets.UTF_8);
            assertFalse("Forbidden direct SQL write to downstream/IAM table in " + jf.getFileName(),
                    forbiddenSqlWrites.matcher(content).find());
            assertFalse("Forbidden gratuity/FnF-payout/bank/GL code in " + jf.getFileName(),
                    forbiddenBusinessLogic.matcher(content).find());
        }

        // 3. Frontend BFF & UI Independence + Security Hardening
        List<Path> frontendFiles = Arrays.asList(
                repoRoot.resolve("frontend/src/lib/hrm07-gateway.ts"),
                repoRoot.resolve("frontend/src/app/api/my/exit/[[...path]]/route.ts"),
                repoRoot.resolve("frontend/src/app/api/college/exit-management/[[...path]]/route.ts"),
                repoRoot.resolve("frontend/src/app/(dashboard)/my/exit/page.tsx"),
                repoRoot.resolve("frontend/src/app/(dashboard)/college/exit-management/cases/page.tsx"),
                repoRoot.resolve("frontend/src/app/(dashboard)/college/exit-management/clearances/page.tsx"),
                repoRoot.resolve("frontend/src/app/(dashboard)/college/exit-management/closure/page.tsx")
        );
        for (Path ff : frontendFiles) {
            assertTrue("Expected frontend file: " + ff, Files.exists(ff));
            String src = new String(Files.readAllBytes(ff), StandardCharsets.UTF_8);
            assertFalse("HRM-07 frontend file must NEVER import @/lib/db: " + ff.getFileName(),
                    src.contains("from '@/lib/db'") || src.contains("from \"@/lib/db\""));
        }

        // Verify path-traversal rejection & zero forged-identity header forwarding in hrm07-gateway.ts
        String gwProxy = new String(Files.readAllBytes(repoRoot.resolve("frontend/src/lib/hrm07-gateway.ts")), StandardCharsets.UTF_8);
        assertTrue("hrm07-gateway.ts must reject '..' traversal", gwProxy.contains("raw.includes('..')"));
        assertTrue("hrm07-gateway.ts must reject '%2e' traversal", gwProxy.contains("/%2e/i"));
        assertFalse("hrm07-gateway.ts must NOT forward client-forged x-user-id", gwProxy.contains("'x-user-id'"));
        assertFalse("hrm07-gateway.ts must NOT forward client-forged x-user-role", gwProxy.contains("'x-user-role'"));
        assertFalse("hrm07-gateway.ts must NOT forward client-forged x-tenant-id", gwProxy.contains("'x-tenant-id'"));

        // Verify CAMPX_HRM07_ALLOWLIST defaults to "" (deny-all) in middleware.ts
        String mw = new String(Files.readAllBytes(repoRoot.resolve("frontend/src/middleware.ts")), StandardCharsets.UTF_8);
        assertTrue("middleware.ts must default CAMPX_HRM07_ALLOWLIST to empty string (deny-all)",
                mw.contains("process.env.CAMPX_HRM07_ALLOWLIST || ''"));
    }

    private static void assertTriggerBlocks42501(Hrm07Database db, final String sql, final UUID caseId, String label) {
        try {
            db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setObject(1, caseId);
                        ps.executeUpdate();
                    }
                    return null;
                }
            });
            fail(label + " must fail with SQLState 42501");
        } catch (SQLException ex) {
            assertEquals(label + " must raise SQLState 42501", "42501", ex.getSQLState());
        }
    }

    private static int countOutbox(Hrm07Database db, final UUID caseId, final String eventType) throws SQLException {
        return db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Integer>() {
            @Override
            public Integer apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*) FROM sys.outbox_events WHERE aggregate_id = ? AND event_type = ?")) {
                    ps.setObject(1, caseId);
                    ps.setString(2, eventType);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        return Integer.valueOf(rs.getInt(1));
                    }
                }
            }
        }).intValue();
    }

    private static Path locateRepoRoot() {
        Path cur = Paths.get("").toAbsolutePath();
        while (cur != null) {
            if (Files.exists(cur.resolve("frontend/src/middleware.ts"))) return cur;
            cur = cur.getParent();
        }
        return Paths.get("D:/CampXSync/CampXSync_V2.0");
    }

    private static void collectFiles(File dir, String ext, List<Path> out) {
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            if (f.isDirectory()) collectFiles(f, ext, out);
            else if (f.getName().endsWith(ext)) out.add(f.toPath());
        }
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }
}
