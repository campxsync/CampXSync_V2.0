package com.campx.hrm.payroll;

import com.campx.hrm.payroll.integration.UpstreamClients;
import com.campx.hrm.payroll.persistence.Hrm05Database;
import com.campx.hrm.payroll.security.Hrm05SecurityContext;
import com.campx.hrm.payroll.service.Hrm05DomainService;
import com.campx.hrm.payroll.util.JsonUtil;
import com.campx.hrm.payroll.util.ProblemJson;
import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runners.MethodSorters;

import java.io.File;
import java.io.FileInputStream;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Live DEV evidence tests closing Part 3 gaps:
 *  - Mid-month segments + join_date & exit_date in fixation_snapshots
 *  - Snapshot canonical hash contains zero statutory slab/tax rates
 *  - Principal-approved exclusion auto-rolls into next SUPPLEMENTARY batch
 *  - Write concurrency: simultaneous approvals, approve-while-seal, reopen-vs-FIN06-read
 *  - Auditor R28 listFixations amount masking
 *  - US-059 2,000-employee live seal timing + 50 concurrent preview requests
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class Hrm05EvidenceGapsIntegrationTest {

    private static final UUID TENANT_A = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID COLLEGE_A = UUID.fromString("a0000000-0000-0000-0000-000000000002");

    private static Hrm05Database db;
    private static Hrm05DomainService service;
    private static boolean dbAvailable = false;

    private static final UUID R18_ID = UUID.fromString("22222222-2222-4222-8222-000000000118");
    private static final UUID R17_ID = UUID.fromString("22222222-2222-4222-8222-000000000117");
    private static final UUID R05_ID = UUID.randomUUID();
    private static final UUID R28_ID = UUID.randomUUID();
    private static final UUID R27_ID = UUID.randomUUID();

    private static Hrm05SecurityContext r18, r17, r05, r28, r27;
    private static UUID sharedGradeId;

    @BeforeClass
    public static void setup() {
        loadEnvAudit();
        String url = System.getProperty("SUPABASE_JDBC_URL", System.getenv("SUPABASE_JDBC_URL"));
        if (url == null || url.trim().isEmpty()) {
            dbAvailable = false;
            return;
        }
        try {
            db = new Hrm05Database();
            service = new Hrm05DomainService(db, new UpstreamClients());
            dbAvailable = db.isHealthy();
        } catch (Exception ex) {
            dbAvailable = false;
            return;
        }
        r18 = ctx(R18_ID, "HR_OFFICER");
        r17 = ctx(R17_ID, "HR_MANAGER");
        r05 = ctx(R05_ID, "PRINCIPAL");
        r28 = ctx(R28_ID, "AUDITOR");
        r27 = ctx(R27_ID, "SERVICE_CLIENT");

        String tag = "GAP" + (System.currentTimeMillis() % 100000);
        Map<String, Object> grade = service.createPayGrade(r17, mapOf(
                "gradeCode", "G-" + tag,
                "name", "Evidence Gap Grade " + tag,
                "designationRef", "PROF",
                "minCtc", "500000.00",
                "maxCtc", "2000000.00"));
        sharedGradeId = UUID.fromString((String) grade.get("id"));
    }

    @AfterClass
    public static void tearDown() {
        if (db != null) db.close();
    }

    private static void loadEnvAudit() {
        File f = new File(".env.audit");
        if (!f.exists()) f = new File("../../../.env.audit");
        if (!f.exists()) return;
        try (FileInputStream fis = new FileInputStream(f)) {
            Properties p = new Properties();
            p.load(fis);
            for (String k : p.stringPropertyNames()) {
                if (System.getProperty(k) == null && System.getenv(k) == null) {
                    System.setProperty(k, p.getProperty(k).replaceAll("^['\"]|['\"]$", ""));
                }
            }
        } catch (Exception ignored) {}
    }

    private static Hrm05SecurityContext ctx(UUID userId, String role) {
        return new Hrm05SecurityContext(TENANT_A, userId, userId, COLLEGE_A, role, "corr-" + role);
    }

    private static List<Map<String, Object>> stdItems(String basic) {
        return Arrays.asList(
                mapOf("componentCode", "BASIC", "componentName", "Basic Pay", "category", "EARNING", "formulaType", "FIXED", "value", basic),
                mapOf("componentCode", "HRA", "componentName", "HRA", "category", "ALLOWANCE", "formulaType", "PCT_OF_BASIC", "value", "40"),
                mapOf("componentCode", "EPF_ER", "componentName", "Employer PF", "category", "EMPLOYER_CONTRIBUTION", "formulaType", "PCT_OF_BASIC", "value", "12"));
    }

    private static UUID createAndApproveFixation(UUID campusId, UUID empId, String effectiveFrom, String basic) {
        Map<String, Object> d = service.draftFixation(r18, mapOf(
                "campusId", campusId.toString(),
                "employeeId", empId.toString(),
                "payGradeId", sharedGradeId.toString(),
                "designationRef", "PROF",
                "fixationReason", "ANNUAL_INCREMENT",
                "effectiveFrom", effectiveFrom,
                "items", stdItems(basic)));
        UUID id = UUID.fromString((String) d.get("id"));
        service.submitFixation(r18, id);
        service.hrReviewFixation(r17, id);
        service.approveFixation(r05, id, "ap-" + id);
        return id;
    }

    @Test
    public void test01_PartB7_MidMonthSegmentsJoinExitDatesAndZeroStatutoryRatesInHash() throws Exception {
        Assume.assumeTrue("DEV DB required", dbAvailable);
        UUID campus = UUID.randomUUID();
        UUID empId = db.withTenantTransaction(r17, new Hrm05Database.SqlWork<UUID>() {
            @Override
            public UUID apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id FROM hrm.employees WHERE tenant_id = ? AND date_of_joining IS NOT NULL LIMIT 1")) {
                    ps.setObject(1, TENANT_A);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? (UUID) rs.getObject(1) : UUID.fromString("a0000000-0000-0000-0000-000000000091");
                    }
                }
            }
        });
        final int yr = 2034 + (int) ((System.currentTimeMillis() / 1000L) % 50L);
        String payPeriod = yr + "-04";

        // Two approved fixations overlapping yr-04: #1 from yr-04-01, #2 mid-month revision from yr-04-15
        UUID fix1 = createAndApproveFixation(campus, empId, yr + "-04-01", "50000.00");
        UUID fix2 = createAndApproveFixation(campus, empId, yr + "-04-15", "60000.00");
        Assert.assertNotEquals(fix1, fix2);

        Map<String, Object> batch = service.createBatch(r17, mapOf("campusId", campus.toString(), "payPeriod", payPeriod, "batchType", "REGULAR"));
        UUID batchId = UUID.fromString((String) batch.get("id"));
        Map<String, Object> sealed = service.sealBatch(r17, batchId, "seal-mid-" + batchId);
        Assert.assertEquals("SEALED", sealed.get("status"));
        Assert.assertEquals(Integer.valueOf(1), sealed.get("employeeCount"));

        // Verify persisted fixation_snapshots row: 2 dated segments, join_date present, statutory_slab_version_json = {}, statutory_rate_version_ref IS NULL
        db.withTenantTransaction(r17, new Hrm05Database.SqlWork<Void>() {
            @Override
            public Void apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT structure_segments_json::text, statutory_slab_version_json::text, statutory_rate_version_ref, join_date, exit_date, line_sha256 " +
                        "FROM hrm.fixation_snapshots WHERE tenant_id = ? AND batch_id = ? AND employee_id = ?")) {
                    ps.setObject(1, TENANT_A);
                    ps.setObject(2, batchId);
                    ps.setObject(3, empId);
                    try (ResultSet rs = ps.executeQuery()) {
                        Assert.assertTrue("Snapshot row must exist", rs.next());
                        String segsJson = rs.getString(1);
                        String slabJson = rs.getString(2);
                        String rateRef = rs.getString(3);
                        Date joinDate = rs.getDate(4);
                        String lineSha = rs.getString(6);

                        Assert.assertTrue("First segment must start " + yr + "-04-01", segsJson.contains(yr + "-04-01"));
                        Assert.assertTrue("First segment must end " + yr + "-04-14", segsJson.contains(yr + "-04-14"));
                        Assert.assertTrue("Second segment must start " + yr + "-04-15", segsJson.contains(yr + "-04-15"));
                        Assert.assertTrue("Second segment must end " + yr + "-04-30", segsJson.contains(yr + "-04-30"));
                        Assert.assertEquals("Snapshot must contain zero statutory slabs", "{}", slabJson);
                        Assert.assertNull("statutory_rate_version_ref must be NULL (FIN-06 owned)", rateRef);
                        Assert.assertFalse("Snapshot segments must not contain slab/tax rate keys",
                                segsJson.contains("slabRate") || segsJson.contains("epfRate") || segsJson.contains("taxSlab"));
                        Assert.assertNotNull("line_sha256 must be populated", lineSha);
                        Assert.assertEquals(64, lineSha.length());
                        // Real DEV employee has date_of_joining populated in hrm.employees
                        Assert.assertNotNull("join_date must be populated from hrm.employees", joinDate);
                    }
                }
                return null;
            }
        });
    }

    @Test
    public void test02_PartB9_PrincipalApprovedExclusionRollsIntoNextSupplementaryBatch() throws Exception {
        Assume.assumeTrue("DEV DB required", dbAvailable);
        UUID campus = UUID.randomUUID();
        UUID empIncluded = UUID.randomUUID();
        UUID empExcluded = UUID.randomUUID();
        String payPeriod = "2032-05";

        // empIncluded has an approved fixation; empExcluded has a pending fixation blocking REGULAR seal
        createAndApproveFixation(campus, empIncluded, "2032-05-01", "52000.00");
        Map<String, Object> pendingDraft = service.draftFixation(r18, mapOf(
                "campusId", campus.toString(),
                "employeeId", empExcluded.toString(),
                "payGradeId", sharedGradeId.toString(),
                "designationRef", "PROF",
                "fixationReason", "NEW_HIRE",
                "effectiveFrom", "2032-05-01",
                "items", stdItems("55000.00")));
        UUID pendingFixId = UUID.fromString((String) pendingDraft.get("id"));
        service.submitFixation(r18, pendingFixId);

        // Create REGULAR batch -> readiness shows blocker & seal fails 422
        Map<String, Object> regBatch = service.createBatch(r17, mapOf("campusId", campus.toString(), "payPeriod", payPeriod, "batchType", "REGULAR"));
        UUID regBatchId = UUID.fromString((String) regBatch.get("id"));
        Map<String, Object> readinessBefore = service.getBatchReadiness(r17, regBatchId);
        Assert.assertEquals(Boolean.FALSE, readinessBefore.get("readyToSeal"));
        try {
            service.sealBatch(r17, regBatchId, "seal-block-" + regBatchId);
            Assert.fail("Expected 422 when pending fixation blocks REGULAR seal");
        } catch (ProblemJson.ApiException ex) {
            Assert.assertEquals(422, ex.getStatus());
        }

        // Request exclusion -> Principal approves exclusion -> REGULAR seals with 1 employee (empIncluded only)
        Map<String, Object> exReq = service.createSealExclusion(r17, mapOf(
                "campusId", campus.toString(), "payPeriod", payPeriod, "employeeId", empExcluded.toString(), "reason", "Pending verification"));
        UUID exId = UUID.fromString((String) exReq.get("id"));
        service.approveSealExclusion(r05, exId);

        Map<String, Object> regSealed = service.sealBatch(r17, regBatchId, "seal-reg-" + regBatchId);
        Assert.assertEquals("SEALED", regSealed.get("status"));
        Assert.assertEquals(Integer.valueOf(1), regSealed.get("employeeCount"));

        // Now approve empExcluded's fixation and seal SUPPLEMENTARY batch -> empExcluded rolls in automatically!
        service.hrReviewFixation(r17, pendingFixId);
        service.approveFixation(r05, pendingFixId, "ap-ex-" + pendingFixId);

        Map<String, Object> suppBatch = service.createBatch(r17, mapOf("campusId", campus.toString(), "payPeriod", payPeriod, "batchType", "SUPPLEMENTARY"));
        UUID suppBatchId = UUID.fromString((String) suppBatch.get("id"));
        Map<String, Object> suppSealed = service.sealBatch(r17, suppBatchId, "seal-supp-" + suppBatchId);
        Assert.assertEquals("SEALED", suppSealed.get("status"));
        Assert.assertTrue("Supplementary batch must include rolled-over excluded employee",
                ((Integer) suppSealed.get("employeeCount")).intValue() >= 2);

        // Verify empExcluded is in suppBatch snapshots AND exclusion row marked ROLLED_OVER with rolled_to_batch_id = suppBatchId
        db.withTenantTransaction(r17, new Hrm05Database.SqlWork<Void>() {
            @Override
            public Void apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*) FROM hrm.fixation_snapshots WHERE tenant_id = ? AND batch_id = ? AND employee_id = ?")) {
                    ps.setObject(1, TENANT_A);
                    ps.setObject(2, suppBatchId);
                    ps.setObject(3, empExcluded);
                    try (ResultSet rs = ps.executeQuery()) {
                        Assert.assertTrue(rs.next() && rs.getInt(1) == 1);
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT status, rolled_to_batch_id FROM hrm.batch_seal_exclusions WHERE tenant_id = ? AND id = ?")) {
                    ps.setObject(1, TENANT_A);
                    ps.setObject(2, exId);
                    try (ResultSet rs = ps.executeQuery()) {
                        Assert.assertTrue(rs.next());
                        Assert.assertEquals("ROLLED_OVER", rs.getString(1));
                        Assert.assertEquals(suppBatchId, rs.getObject(2));
                    }
                }
                return null;
            }
        });
    }

    @Test
    public void test03_AuditorR28ListFixationsMasksAmounts() {
        Assume.assumeTrue("DEV DB required", dbAvailable);
        Map<String, Object> res = service.listFixations(r28, null);
        Assert.assertEquals(Boolean.TRUE, res.get("amountsMaskedByDefault"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) res.get("items");
        if (!items.isEmpty()) {
            Assert.assertEquals("MASKED", items.get(0).get("grossMonthly"));
            Assert.assertEquals("MASKED", items.get(0).get("totalCtcMonthly"));
            Assert.assertEquals("MASKED", items.get(0).get("totalCtcAnnual"));
        }
    }

    @Test
    public void test04_Concurrency_TwoSimultaneousApprovalsOfSameFixation() throws Exception {
        Assume.assumeTrue("DEV DB required", dbAvailable);
        UUID campus = UUID.randomUUID();
        UUID emp = UUID.randomUUID();
        Map<String, Object> d = service.draftFixation(r18, mapOf(
                "campusId", campus.toString(), "employeeId", emp.toString(), "payGradeId", sharedGradeId.toString(),
                "designationRef", "PROF", "fixationReason", "NEW_HIRE", "effectiveFrom", "2032-06-01", "items", stdItems("50000.00")));
        UUID fixId = UUID.fromString((String) d.get("id"));
        service.submitFixation(r18, fixId);
        service.hrReviewFixation(r17, fixId);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        final AtomicInteger successes = new AtomicInteger(0);
        final AtomicInteger conflicts = new AtomicInteger(0);
        try {
            List<Callable<Void>> tasks = new ArrayList<Callable<Void>>();
            for (int i = 0; i < 2; i++) {
                final int idx = i;
                tasks.add(new Callable<Void>() {
                    @Override
                    public Void call() {
                        try {
                            service.approveFixation(r05, fixId, "race-ap-" + fixId + "-" + idx);
                            successes.incrementAndGet();
                        } catch (ProblemJson.ApiException ex) {
                            if (ex.getStatus() == 409) conflicts.incrementAndGet();
                            else throw ex;
                        }
                        return null;
                    }
                });
            }
            List<Future<Void>> futures = pool.invokeAll(tasks);
            for (Future<Void> f : futures) f.get();
        } finally {
            pool.shutdown();
        }
        Assert.assertEquals("Exactly 1 simultaneous approval must succeed", 1, successes.get());
        Assert.assertEquals("Exactly 1 simultaneous approval must receive 409 conflict", 1, conflicts.get());
    }

    @Test
    public void test05_Concurrency_ApprovingWhileSealRuns() throws Exception {
        Assume.assumeTrue("DEV DB required", dbAvailable);
        UUID campus = UUID.randomUUID();
        createAndApproveFixation(campus, UUID.randomUUID(), "2032-07-01", "50000.00");
        // Second fixation in DRAFT -> will be approved concurrently while seal runs
        UUID emp2 = UUID.randomUUID();
        Map<String, Object> d2 = service.draftFixation(r18, mapOf(
                "campusId", campus.toString(), "employeeId", emp2.toString(), "payGradeId", sharedGradeId.toString(),
                "designationRef", "PROF", "fixationReason", "NEW_HIRE", "effectiveFrom", "2032-07-01", "items", stdItems("51000.00")));
        UUID fix2 = UUID.fromString((String) d2.get("id"));
        service.submitFixation(r18, fix2);
        service.hrReviewFixation(r17, fix2);
        // Put emp2 on SALARY_HOLD so seal is not blocked by pending status while race runs
        service.setSalaryHold(r05, mapOf("fixationId", fix2.toString(), "salaryHoldFlag", Boolean.TRUE, "reason", "Race setup"));

        Map<String, Object> b = service.createBatch(r17, mapOf("campusId", campus.toString(), "payPeriod", "2032-07", "batchType", "REGULAR"));
        UUID batchId = UUID.fromString((String) b.get("id"));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Map<String, Object>> fSeal = pool.submit(new Callable<Map<String, Object>>() {
                @Override
                public Map<String, Object> call() {
                    return service.sealBatch(r17, batchId, "race-seal-" + batchId);
                }
            });
            Future<Map<String, Object>> fApprove = pool.submit(new Callable<Map<String, Object>>() {
                @Override
                public Map<String, Object> call() {
                    return service.approveFixation(r05, fix2, "race-ap2-" + fix2);
                }
            });
            Map<String, Object> sealRes = fSeal.get();
            Map<String, Object> apRes = fApprove.get();
            Assert.assertEquals("SEALED", sealRes.get("status"));
            Assert.assertEquals("APPROVED", apRes.get("status"));
        } finally {
            pool.shutdown();
        }
    }

    @Test
    public void test06_Concurrency_ReopenRacingFin06Read() throws Exception {
        Assume.assumeTrue("DEV DB required", dbAvailable);
        UUID campus = UUID.randomUUID();
        createAndApproveFixation(campus, UUID.randomUUID(), "2032-08-01", "50000.00");
        Map<String, Object> b = service.createBatch(r17, mapOf("campusId", campus.toString(), "payPeriod", "2032-08", "batchType", "REGULAR"));
        UUID batchId = UUID.fromString((String) b.get("id"));
        service.sealBatch(r17, batchId, "seal-race-reopen-" + batchId);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Map<String, Object>> fReopen = pool.submit(new Callable<Map<String, Object>>() {
                @Override
                public Map<String, Object> call() {
                    return service.reopenBatch(r17, batchId, mapOf("reason", "Concurrent reopen race test"));
                }
            });
            Future<Map<String, Object>> fRead = pool.submit(new Callable<Map<String, Object>>() {
                @Override
                public Map<String, Object> call() {
                    return service.getFin06PaginatedBatch(r27, "2032-08", campus, "REGULAR", 0, 50);
                }
            });
            Map<String, Object> reopenRes = fReopen.get();
            Map<String, Object> readRes = fRead.get();
            Assert.assertEquals("REOPENED", reopenRes.get("status"));
            Assert.assertEquals(Boolean.TRUE, reopenRes.get("isVoided"));
            Assert.assertNotNull(readRes.get("snapshots"));
        } finally {
            pool.shutdown();
        }

        // Post-reopen: FIN-06 read must exclude the voided batch (0 rows)
        Map<String, Object> after = service.getFin06PaginatedBatch(r27, "2032-08", campus, "REGULAR", 0, 50);
        Assert.assertEquals(Integer.valueOf(0), after.get("count"));
    }

    @Test
    public void test07_Us059_Load2000EmployeesSealAnd50ConcurrentRequests() throws Exception {
        Assume.assumeTrue("DEV DB required", dbAvailable);
        UUID loadCampus = UUID.randomUUID();
        String payPeriod = "2033-01";
        final int N = 2000;

        // Seed 2,000 APPROVED fixations in an isolated campus in 1 fast JDBC batch
        db.withTenantTransaction(r17, new Hrm05Database.SqlWork<Void>() {
            @Override
            public Void apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO hrm.salary_fixations " +
                        "(tenant_id, campus_id, employee_id, pay_grade_id, designation_ref, fixation_reason, effective_from, " +
                        "gross_monthly, total_ctc_monthly, total_ctc_annual, status, drafter_id, approved_by, approved_at, created_by) " +
                        "VALUES (?, ?, ?, ?, 'PROF', 'ANNUAL_INCREMENT', DATE '2033-01-01', 70000.00, 76000.00, 912000.00, 'APPROVED', ?, ?, now(), ?)")) {
                    for (int i = 0; i < N; i++) {
                        ps.setObject(1, TENANT_A);
                        ps.setObject(2, loadCampus);
                        ps.setObject(3, UUID.randomUUID());
                        ps.setObject(4, sharedGradeId);
                        ps.setObject(5, R18_ID);
                        ps.setObject(6, R05_ID);
                        ps.setObject(7, R18_ID);
                        ps.addBatch();
                        if ((i + 1) % 500 == 0) ps.executeBatch();
                    }
                    ps.executeBatch();
                }
                return null;
            }
        });

        Map<String, Object> batch = service.createBatch(r17, mapOf("campusId", loadCampus.toString(), "payPeriod", payPeriod, "batchType", "REGULAR"));
        UUID batchId = UUID.fromString((String) batch.get("id"));

        long t0 = System.currentTimeMillis();
        Map<String, Object> sealed = service.sealBatch(r17, batchId, "load-2000-" + batchId);
        long elapsedMs = System.currentTimeMillis() - t0;
        System.out.println("HRM05_LOAD_2000_SEAL_MS=" + elapsedMs + " employees=" + sealed.get("employeeCount"));

        Assert.assertEquals("SEALED", sealed.get("status"));
        Assert.assertEquals(Integer.valueOf(N), sealed.get("employeeCount"));
        Assert.assertTrue("2,000-employee seal must complete within 30s SLA (observed " + elapsedMs + "ms)", elapsedMs <= 30000L);

        // 50 concurrent preview requests
        ExecutorService pool = Executors.newFixedThreadPool(16);
        try {
            List<Callable<Map<String, Object>>> tasks = new ArrayList<Callable<Map<String, Object>>>();
            for (int i = 0; i < 50; i++) {
                final int idx = i;
                tasks.add(new Callable<Map<String, Object>>() {
                    @Override
                    public Map<String, Object> call() {
                        return service.previewFixation(r18, mapOf("items", stdItems(String.valueOf(50000 + idx * 100))));
                    }
                });
            }
            long c0 = System.currentTimeMillis();
            List<Future<Map<String, Object>>> results = pool.invokeAll(tasks);
            for (Future<Map<String, Object>> f : results) {
                Map<String, Object> r = f.get();
                Assert.assertNotNull(r.get("totalCtcAnnual"));
            }
            long cElapsed = System.currentTimeMillis() - c0;
            System.out.println("HRM05_CONCURRENT_50_PREVIEW_MS=" + cElapsed);
        } finally {
            pool.shutdown();
        }
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }
}
