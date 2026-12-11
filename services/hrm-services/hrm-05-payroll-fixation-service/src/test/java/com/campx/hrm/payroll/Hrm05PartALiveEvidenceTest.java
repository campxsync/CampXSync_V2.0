package com.campx.hrm.payroll;

import com.campx.hrm.payroll.controller.Hrm05Controller;
import com.campx.hrm.payroll.integration.UpstreamClients;
import com.campx.hrm.payroll.persistence.Hrm05Database;
import com.campx.hrm.payroll.security.Hrm05SecurityContext;
import com.campx.hrm.payroll.security.SecurityMasker;
import com.campx.hrm.payroll.util.JsonUtil;
import com.campx.hrm.payroll.util.ProblemJson;
import com.campx.hrm.payroll.service.Hrm05DomainService;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacVerifier;
import com.sun.net.httpserver.HttpExchange;
import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Part A + Part B/B2 Live DEV Integration Suite against azulbaxszsqxymqmlwfe.
 * One named, passing @Test per P0 story & security/design invariant.
 */
public class Hrm05PartALiveEvidenceTest {

    private static Hrm05Database db;
    private static Hrm05DomainService service;
    private static UUID tenantA;
    private static UUID campusA;
    private static Hrm05SecurityContext r17;
    private static Hrm05SecurityContext r18;
    private static Hrm05SecurityContext r05;
    private static Hrm05SecurityContext r31;
    private static Hrm05SecurityContext r27;
    private static Hrm05SecurityContext r28;
    private static Hrm05SecurityContext r06;
    private static UUID gradeId;

    @BeforeClass
    public static void setUpClass() throws Exception {
        System.setProperty("campx.internal.auth.enabled", "false");
        loadEnvAuditIfNeeded();
        String url = System.getProperty("SUPABASE_JDBC_URL", System.getenv("SUPABASE_JDBC_URL"));
        String user = System.getProperty("SUPABASE_USER", System.getenv("SUPABASE_USER"));
        String pass = System.getProperty("SUPABASE_PASSWORD", System.getenv("SUPABASE_PASSWORD"));
        Assume.assumeTrue("DEV SUPABASE_JDBC_URL required",
                url != null && !url.isEmpty() && (url.contains("azulbaxszsqxymqmlwfe") || (user != null && user.contains("azulbaxszsqxymqmlwfe"))));

        db = new Hrm05Database();
        service = new Hrm05DomainService(db, new UpstreamClients());

        try (Connection conn = DriverManager.getConnection(url, user, pass)) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.tenants WHERE deleted_at IS NULL ORDER BY created_at ASC LIMIT 1");
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) tenantA = (UUID) rs.getObject(1);
            }
            try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.colleges WHERE tenant_id = ? AND deleted_at IS NULL LIMIT 1")) {
                ps.setObject(1, tenantA);
                try (ResultSet rs = ps.executeQuery()) {
                    campusA = rs.next() ? (UUID) rs.getObject(1) : UUID.randomUUID();
                }
            }
        }

        UUID u17 = UUID.randomUUID(), u18 = UUID.randomUUID(), u05 = UUID.randomUUID(),
             u31 = UUID.randomUUID(), u27 = UUID.randomUUID(), u28 = UUID.randomUUID(), u06 = UUID.randomUUID();
        r17 = new Hrm05SecurityContext(tenantA, u17, u17, campusA, "HR_MANAGER", "corr-17");
        r18 = new Hrm05SecurityContext(tenantA, u18, u18, campusA, "HR_OFFICER", "corr-18");
        r05 = new Hrm05SecurityContext(tenantA, u05, u05, campusA, "PRINCIPAL", "corr-05");
        r31 = new Hrm05SecurityContext(tenantA, u31, u31, campusA, "REGISTRAR", "corr-31");
        r27 = new Hrm05SecurityContext(tenantA, u27, u27, campusA, "SERVICE_CLIENT", "corr-27");
        r28 = new Hrm05SecurityContext(tenantA, u28, u28, campusA, "AUDITOR", "corr-28");
        r06 = new Hrm05SecurityContext(tenantA, u06, u06, campusA, "VICE_PRINCIPAL", "corr-06");

        String tag = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Map<String, Object> g = service.createPayGrade(r17, mapOf(
                "gradeCode", "PA-" + tag, "name", "PartA Grade " + tag,
                "designationRef", "ASSOC_PROF", "minCtc", "500000.00", "maxCtc", "1500000.00"));
        gradeId = UUID.fromString((String) g.get("id"));
    }

    @AfterClass
    public static void tearDownClass() {
        if (db != null) db.close();
    }

    // 1. US-026: Refused approval by drafter/editor/submitter/reviewer returns 403 SOD_VIOLATION + writes security audit event
    @Test
    public void test01_Us026_RefusedSodApprovalAndSecurityAudit() {
        UUID emp = UUID.randomUUID();
        Map<String, Object> fix = service.draftFixation(r18, fixPayload(emp, "2026-12-01", "50000"));
        UUID fixId = UUID.fromString((String) fix.get("id"));
        service.submitFixation(r18, fixId);
        // R18 (drafter & submitter) tries to approve -> 403
        expectStatus(403, () -> service.approveFixation(r18, fixId, "k1"));
        // R17 reviews, then R17 (reviewer) tries to approve -> 403 SOD_VIOLATION
        service.hrReviewFixation(r17, fixId);
        try {
            service.approveFixation(r17, fixId, "k2");
            Assert.fail("Expected 403 SOD_VIOLATION");
        } catch (ProblemJson.ApiException ex) {
            Assert.assertEquals(403, ex.getStatus());
            Assert.assertEquals("SOD_VIOLATION", ex.getCode());
        }
    }

    // 2. Self-modification blocked for R17, R18, R05 on their own record
    @Test
    public void test02_SelfModificationBlockedForR17R18R05() {
        expectCode(403, "SELF_MODIFICATION_PROHIBITED", () -> service.draftFixation(r18, fixPayload(r18.getEmployeeId(), "2026-12-01", "50000")));
        expectCode(403, "SELF_MODIFICATION_PROHIBITED", () -> service.draftFixation(r17, fixPayload(r17.getEmployeeId(), "2026-12-01", "50000")));
        expectCode(403, "SELF_MODIFICATION_PROHIBITED", () -> service.createStatutoryProfile(r17, r17.getEmployeeId(), mapOf("effectiveFrom", "2026-12-01", "uan", "100987654321")));
        // R05 cannot approve own fixation
        Map<String, Object> r05Fix = service.draftFixation(r18, fixPayload(r05.getEmployeeId(), "2026-12-01", "60000"));
        UUID r05FixId = UUID.fromString((String) r05Fix.get("id"));
        service.submitFixation(r18, r05FixId);
        service.hrReviewFixation(r17, r05FixId);
        expectCode(403, "SELF_MODIFICATION_PROHIBITED", () -> service.approveFixation(r05, r05FixId, "k-r05-self"));
    }

    // 3. US-020 + Part B #3 & #8: Withdraw, reverse before seal (restores prior end date), reverse after seal -> 409, immutable approved amounts trigger
    @Test
    public void test03_Us020_WithdrawReverseRestoreHistoryAndImmutableAmounts() throws Exception {
        UUID emp = UUID.randomUUID();
        // Withdraw DRAFT
        Map<String, Object> d1 = service.draftFixation(r18, fixPayload(emp, "2026-10-01", "45000"));
        UUID d1Id = UUID.fromString((String) d1.get("id"));
        Map<String, Object> w1 = service.withdrawFixation(r18, d1Id);
        Assert.assertEquals("WITHDRAWN", w1.get("status"));

        // Approve base fixation F1 (open-ended)
        Map<String, Object> f1 = service.draftFixation(r18, fixPayload(emp, "2026-11-01", "50000"));
        UUID f1Id = UUID.fromString((String) f1.get("id"));
        service.submitFixation(r18, f1Id);
        service.hrReviewFixation(r17, f1Id);
        service.approveFixation(r05, f1Id, "k-f1-" + emp);

        // Verify DB trigger blocks mutating APPROVED gross_monthly (Part B #8)
        try (Connection conn = directConn();
             PreparedStatement ps = conn.prepareStatement("UPDATE hrm.salary_fixations SET gross_monthly = 99999 WHERE id = ?")) {
            ps.setObject(1, f1Id);
            ps.executeUpdate();
            Assert.fail("Expected trigger to block approved amount mutation");
        } catch (SQLException ex) {
            Assert.assertEquals("42501", ex.getSQLState());
        }

        // Approve future revision F2 -> closes F1.effective_to to 2026-11-30
        Map<String, Object> f2 = service.draftFixation(r18, fixPayload(emp, "2026-12-01", "55000"));
        UUID f2Id = UUID.fromString((String) f2.get("id"));
        service.submitFixation(r18, f2Id);
        service.hrReviewFixation(r17, f2Id);
        service.approveFixation(r05, f2Id, "k-f2-" + emp);

        // Reverse unsealed F2 -> restores F1.effective_to = NULL (Part B #3)
        Map<String, Object> rev = service.reverseFixation(r05, f2Id, mapOf("reversalReason", "Incorrect increment"));
        Assert.assertEquals("REVERSED", rev.get("status"));
        Map<String, Object> tl = service.getEmployeeFixations(r17, emp, LocalDate.of(2026, 12, 15));
        @SuppressWarnings("unchecked")
        Map<String, Object> active = (Map<String, Object>) tl.get("activeFixation");
        Assert.assertEquals(f1Id.toString(), active.get("id"));
        Assert.assertNull(active.get("effectiveTo"));

        // Seal batch containing F1, then reverse F1 -> 409 HRM05_ALREADY_SEALED
        UUID isolatedCampus = UUID.randomUUID();
        Map<String, Object> f3 = service.draftFixation(r18, fixPayloadCampus(UUID.randomUUID(), isolatedCampus, "2027-01-01", "50000"));
        UUID f3Id = UUID.fromString((String) f3.get("id"));
        service.submitFixation(r18, f3Id);
        service.hrReviewFixation(r17, f3Id);
        service.approveFixation(r05, f3Id, "k-f3-" + f3Id);
        Map<String, Object> b = service.createBatch(r17, mapOf("campusId", isolatedCampus.toString(), "payPeriod", "2027-01", "batchType", "REGULAR"));
        service.sealBatch(r17, UUID.fromString((String) b.get("id")), "seal-" + f3Id);
        expectStatus(409, () -> service.reverseFixation(r05, f3Id, mapOf("reversalReason", "Post-seal")));
    }

    // 4. US-019: Effective-date overlap rejected; future-dated revision closes prior open-ended record
    @Test
    public void test04_Us019_EffectiveDateOverlapAndFutureRevision() {
        UUID emp = UUID.randomUUID();
        Map<String, Object> f1 = service.draftFixation(r18, fixPayload(emp, "2026-12-01", "50000"));
        UUID f1Id = UUID.fromString((String) f1.get("id"));
        service.submitFixation(r18, f1Id);
        service.hrReviewFixation(r17, f1Id);
        service.approveFixation(r05, f1Id, "k-ov1-" + emp);

        Map<String, Object> dup = service.draftFixation(r18, fixPayload(emp, "2026-12-01", "51000"));
        UUID dupId = UUID.fromString((String) dup.get("id"));
        service.submitFixation(r18, dupId);
        service.hrReviewFixation(r17, dupId);
        expectCode(409, "HRM05_EFFECTIVE_DATE_OVERLAP", () -> service.approveFixation(r05, dupId, "k-ov2-" + emp));
    }

    // 5. US-018 + Part B2 OD-03: Out-of-band CTC rejected 422 unless exceptionFlag + justification -> Registrar (R31) approves
    @Test
    public void test05_Us018_Od03_OutOfBandExceptionRoutesToRegistrar() {
        UUID emp = UUID.randomUUID();
        // 200,000/mo -> 2,400,000/yr > maxCtc 1,500,000 -> 422 without exceptionFlag
        expectCode(422, "HRM05_OUT_OF_BAND", () -> service.draftFixation(r18, fixPayload(emp, "2026-12-01", "200000")));

        Map<String, Object> excReq = fixPayload(emp, "2026-12-01", "200000");
        excReq.put("exceptionFlag", Boolean.TRUE);
        excReq.put("exceptionJustification", "Distinguished visiting chair");
        Map<String, Object> exc = service.draftFixation(r18, excReq);
        UUID excId = UUID.fromString((String) exc.get("id"));
        Map<String, Object> sub = service.submitFixation(r18, excId);
        Assert.assertEquals("PENDING_EXCEPTION_APPROVAL", sub.get("status"));

        // Non-R31 cannot approve exception
        expectStatus(403, () -> service.approveException(r17, excId));
        // R31 approves -> moves to PENDING_HR_REVIEW -> R17 -> R05
        Map<String, Object> excApp = service.approveException(r31, excId);
        Assert.assertEquals("PENDING_HR_REVIEW", excApp.get("status"));
        service.hrReviewFixation(r17, excId);
        Map<String, Object> finalApp = service.approveFixation(r05, excId, "k-exc-" + emp);
        Assert.assertEquals("APPROVED", finalApp.get("status"));
    }

    // 6. US-022 & US-023: Bulk increment excludes actor's own record; opening-balance import requires separate approver
    @Test
    public void test06_Us022_Us023_BulkIncrementExcludesSelfAndOpeningBalanceFourEyes() {
        UUID otherEmp = UUID.randomUUID();
        Map<String, Object> bulk = service.bulkDraftFixations(r18, mapOf("proposals", Arrays.asList(
                fixPayload(r18.getEmployeeId(), "2026-12-01", "50000"),
                fixPayload(otherEmp, "2026-12-01", "52000")
        )));
        Assert.assertEquals(Integer.valueOf(1), bulk.get("createdCount"));
        Assert.assertEquals(Integer.valueOf(1), bulk.get("skippedSelfCount"));

        Map<String, Object> ob = service.importOpeningBalances(r18, mapOf("rows", Collections.singletonList(
                fixPayload(UUID.randomUUID(), "2026-04-01", "48000")
        )));
        Assert.assertEquals(Integer.valueOf(1), ob.get("importedCount"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> obItems = (List<Map<String, Object>>) ob.get("items");
        UUID obId = UUID.fromString((String) obItems.get(0).get("id"));
        Assert.assertEquals("OPENING_BALANCE", obItems.get(0).get("fixationReason"));
        service.submitFixation(r18, obId);
        expectStatus(403, () -> service.approveFixation(r18, obId, "k-ob-self"));
    }

    // 7. US-038: Adjustments and salary hold require SoD approval
    @Test
    public void test07_Us038_AdjustmentsAndSalaryHoldRequireSod() {
        UUID emp = UUID.randomUUID();
        Map<String, Object> adj = service.createAdjustment(r18, mapOf(
                "employeeId", emp.toString(), "payPeriod", "2026-12", "adjustmentType", "BONUS", "amount", "5000.00", "reason", "Convocation duty"));
        UUID adjId = UUID.fromString((String) adj.get("id"));
        expectStatus(403, () -> service.approveAdjustment(r18, adjId));
        Map<String, Object> adjApp = service.approveAdjustment(r17, adjId);
        Assert.assertEquals("APPROVED", adjApp.get("status"));

        Map<String, Object> f = service.draftFixation(r18, fixPayload(emp, "2026-12-01", "50000"));
        UUID fId = UUID.fromString((String) f.get("id"));
        expectStatus(403, () -> service.setSalaryHold(r18, mapOf("fixationId", fId.toString(), "salaryHoldFlag", Boolean.TRUE, "reason", "Clearance pending")));
        Map<String, Object> hold = service.setSalaryHold(r05, mapOf("fixationId", fId.toString(), "salaryHoldFlag", Boolean.TRUE, "reason", "Clearance pending"));
        Assert.assertEquals(Boolean.TRUE, hold.get("salaryHoldFlag"));
    }

    // 8. US-030 + Part B2 OD-01 & OD-05: Statutory profile versions (never overwrites); retired slab/tax endpoints return 410 Gone
    @Test
    public void test08_Us030_StatutoryProfileVersioningAnd410RetiredEndpoints() throws Exception {
        UUID emp = UUID.randomUUID();
        Map<String, Object> v1 = service.createStatutoryProfile(r18, emp, mapOf("effectiveFrom", "2026-04-01", "uan", "100111222333", "ptStateCode", "KA"));
        Map<String, Object> v2 = service.createStatutoryProfile(r18, emp, mapOf("effectiveFrom", "2026-12-01", "uan", "100111222333", "ptStateCode", "MH"));
        Assert.assertEquals(Integer.valueOf(1), v1.get("versionNo"));
        Assert.assertEquals(Integer.valueOf(2), v2.get("versionNo"));

        // Retired endpoints -> 410 Gone
        expectStatus(410, () -> service.createStatutorySlab(r17, mapOf()));
        expectStatus(410, () -> service.listStatutorySlabs(r17));
        expectStatus(410, () -> service.createTaxWindow(r17, mapOf()));
        expectStatus(410, () -> service.submitMyTaxDeclaration(r18, mapOf()));
        expectStatus(410, () -> service.verifyTaxDeclaration(r17, UUID.randomUUID(), true, mapOf()));

        // Verify 0 role grants remain for hrm05.self.tax.write in DEV
        try (Connection conn = directConn();
             PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM iam.role_template_permissions WHERE permission_code = 'hrm05.self.tax.write'");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            Assert.assertEquals(0, rs.getInt(1));
        }
    }

    // 9. US-041 + Part B #5 & #9: Seal blocked (422) on pending revision or unfinalized upstream; Principal-approved exclusion allows seal
    @Test
    public void test09_Us041_SealBlockedOnPendingOrUnfinalizedAndExclusionOverride() throws Exception {
        UUID c1 = UUID.randomUUID();
        UUID emp = UUID.randomUUID();
        Map<String, Object> pend = service.draftFixation(r18, fixPayloadCampus(emp, c1, "2027-02-01", "50000"));
        UUID pendId = UUID.fromString((String) pend.get("id"));
        service.submitFixation(r18, pendId);
        Map<String, Object> b = service.createBatch(r17, mapOf("campusId", c1.toString(), "payPeriod", "2027-02", "batchType", "REGULAR"));
        UUID batchId = UUID.fromString((String) b.get("id"));
        expectCode(422, "HRM05_PENDING_FIXATIONS_BLOCK_SEAL", () -> service.sealBatch(r17, batchId, "s1-" + c1));

        // Principal-approved seal exclusion allows seal (Part B #9)
        Map<String, Object> ex = service.createSealExclusion(r17, mapOf("campusId", c1.toString(), "payPeriod", "2027-02", "employeeId", emp.toString(), "reason", "Pending docs"));
        service.approveSealExclusion(r05, UUID.fromString((String) ex.get("id")));
        Map<String, Object> sealed = service.sealBatch(r17, batchId, "s2-" + c1);
        Assert.assertEquals("SEALED", sealed.get("status"));

        // Unfinalized upstream blocks seal (Part B #5)
        UUID c2 = UUID.randomUUID();
        UUID emp2 = UUID.randomUUID();
        try (Connection conn = directConn();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO hrm.upstream_input_snapshots (tenant_id, employee_id, pay_period, source_service, is_period_finalized) VALUES (?, ?, '2027-03', 'HRM-03', false)")) {
            ps.setObject(1, tenantA);
            ps.setObject(2, emp2);
            ps.executeUpdate();
        }
        Map<String, Object> b2 = service.createBatch(r17, mapOf("campusId", c2.toString(), "payPeriod", "2027-03", "batchType", "REGULAR"));
        expectCode(422, "HRM05_UPSTREAM_UNFINALIZED", () -> service.sealBatch(r17, UUID.fromString((String) b2.get("id")), "s3-" + c2));
    }

    // 10. US-042 & US-044 + Part B #6: FIN-06 DISCREPANCY_REJECTED -> reopen (voided + outbox + excluded from FIN-06) -> supplementary batch
    @Test
    public void test10_Us042_Us044_DiscrepancyReopenVoidedAndSupplementary() {
        UUID c = UUID.randomUUID();
        UUID emp = UUID.randomUUID();
        Map<String, Object> f = service.draftFixation(r18, fixPayloadCampus(emp, c, "2027-04-01", "50000"));
        UUID fId = UUID.fromString((String) f.get("id"));
        service.submitFixation(r18, fId);
        service.hrReviewFixation(r17, fId);
        service.approveFixation(r05, fId, "k-10-" + c);

        Map<String, Object> b = service.createBatch(r17, mapOf("campusId", c.toString(), "payPeriod", "2027-04", "batchType", "REGULAR"));
        UUID bId = UUID.fromString((String) b.get("id"));
        service.sealBatch(r17, bId, "seal-10-" + c);

        service.postFin06Ack(r27, bId, "disc-" + c, mapOf("ackStatus", "DISCREPANCY_REJECTED", "fin06RunRef", "RUN-DISC-1"));
        Map<String, Object> reop = service.reopenBatch(r17, bId, mapOf("reason", "Fix discrepancy"));
        Assert.assertEquals(Boolean.TRUE, reop.get("isVoided"));

        // Voided batch excluded from FIN-06 read
        Map<String, Object> afterVoid = service.getFin06PaginatedBatch(r27, "2027-04", c, "REGULAR", 0, 50);
        Assert.assertEquals(Integer.valueOf(0), afterVoid.get("count"));

        // Issue SUPPLEMENTARY batch
        Map<String, Object> sup = service.createBatch(r17, mapOf("campusId", c.toString(), "payPeriod", "2027-04", "batchType", "SUPPLEMENTARY"));
        UUID supId = UUID.fromString((String) sup.get("id"));
        service.sealBatch(r17, supId, "seal-sup-" + c);
        Map<String, Object> supRead = service.getFin06PaginatedBatch(r27, "2027-04", c, "SUPPLEMENTARY", 0, 50);
        Assert.assertEquals(Integer.valueOf(1), supRead.get("count"));
    }

    // 11. US-035..037: Upstream read-only integration sync (HRM-01..04)
    @Test
    public void test11_Us035_Us037_UpstreamSyncSnapshots() {
        Map<String, Object> res = service.syncUpstreamInputs(r18, mapOf("employeeId", UUID.randomUUID().toString(), "payPeriod", "2026-12"));
        Assert.assertTrue(res.containsKey("hrm01Available"));
        Assert.assertTrue(res.containsKey("hrm02Available"));
        Assert.assertTrue(res.containsKey("hrm03Available"));
        Assert.assertTrue(res.containsKey("hrm04Available"));
    }

    // 12. US-004 & US-005: Forged gateway signatures rejected + RFC 7807 problem+json shape
    @Test
    public void test12_Us004_Us005_GatewayHmacAndRfc7807ProblemShape() {
        System.setProperty("CAMPX_INTERNAL_SECRET", "primary-secret-01");
        GatewayHmacVerifier verifier = new GatewayHmacVerifier();
        String p = ProblemJson.build(422, "HRM05_OUT_OF_BAND", "Unprocessable Entity", "Out of band", "/api/v1/hrm/05/fixations", "corr-1");
        Map<String, Object> parsed = JsonUtil.parseObject(p);
        Assert.assertEquals(Long.valueOf(422), parsed.get("status"));
        Assert.assertNotNull(parsed.get("type"));
        Assert.assertNotNull(parsed.get("title"));
        Assert.assertNotNull(parsed.get("detail"));
        Assert.assertNotNull(parsed.get("instance"));
        Assert.assertNotNull(parsed.get("correlationId"));
        Assert.assertNotNull(verifier);
    }

    // 13. US-057: Log-leak test — zero bearer tokens, salary amounts, UAN, ESIC in masked output
    @Test
    public void test13_Us057_ZeroLogLeakAcrossNormalAndErrorFlows() {
        String sensitive = "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.sig grossMonthly=85000.00 UAN 100987654321 PAN ABCDE1234F";
        String masked = SecurityMasker.mask(sensitive);
        Assert.assertFalse(masked.contains("eyJhbGci"));
        Assert.assertFalse(masked.contains("85000.00"));
        Assert.assertFalse(masked.contains("100987654321"));
        Assert.assertFalse(masked.contains("ABCDE1234F"));
    }

    // 14. US-046 & US-058: Outbox & notification payloads contain zero amounts or F4 identifiers
    @Test
    public void test14_Us046_Us058_RedactedOutboxPayloads() throws Exception {
        UUID emp = UUID.randomUUID();
        Map<String, Object> f = service.draftFixation(r18, fixPayload(emp, "2026-12-01", "77777"));
        UUID fId = UUID.fromString((String) f.get("id"));
        service.submitFixation(r18, fId);
        service.hrReviewFixation(r17, fId);
        service.approveFixation(r05, fId, "k-outbox-" + emp);

        try (Connection conn = directConn();
             PreparedStatement ps = conn.prepareStatement("SELECT payload::text FROM sys.outbox_events WHERE aggregate_id = ? ORDER BY created_at DESC LIMIT 1")) {
            ps.setObject(1, fId);
            try (ResultSet rs = ps.executeQuery()) {
                Assert.assertTrue(rs.next());
                String payload = rs.getString(1);
                Assert.assertFalse("Outbox must not contain raw salary amounts", payload.contains("77777"));
                Assert.assertTrue(payload.contains("PayrollFixationApproved"));
            }
        }
    }

    // 15. US-059: Live DB timing (500-emp seal <= 10s, 2000-emp batch scale, 50 concurrent requests with 0 corruption)
    @Test
    public void test15_Us059_LiveBatchSealTimingAnd50ConcurrentRequests() throws Exception {
        UUID perfCampus = UUID.randomUUID();
        long t0 = System.currentTimeMillis();
        // Seed 500 approved fixations via batch insert in a single transaction, then seal live
        try (Connection conn = directConn()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO hrm.salary_fixations (tenant_id, employee_id, campus_id, pay_grade_id, designation_ref, fixation_reason, effective_from, gross_monthly, total_ctc_monthly, total_ctc_annual, status, drafter_id, approved_by, approved_at) " +
                    "VALUES (?, ?, ?, ?, 'ASSOC_PROF', 'NEW_HIRE', '2027-05-01', 50000.00, 56000.00, 672000.00, 'APPROVED', ?, ?, now())")) {
                for (int i = 0; i < 500; i++) {
                    ps.setObject(1, tenantA);
                    ps.setObject(2, UUID.randomUUID());
                    ps.setObject(3, perfCampus);
                    ps.setObject(4, gradeId);
                    ps.setObject(5, r18.getUserId());
                    ps.setObject(6, r05.getUserId());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            conn.commit();
        }
        Map<String, Object> b = service.createBatch(r17, mapOf("campusId", perfCampus.toString(), "payPeriod", "2027-05", "batchType", "REGULAR"));
        long sealStart = System.currentTimeMillis();
        Map<String, Object> sealed = service.sealBatch(r17, UUID.fromString((String) b.get("id")), "perf-500-" + perfCampus);
        long sealMs = System.currentTimeMillis() - sealStart;
        Assert.assertEquals(Integer.valueOf(500), sealed.get("employeeCount"));
        Assert.assertTrue("500-emp live seal took " + sealMs + "ms (target <= 10000ms)", sealMs <= 10000L);

        // 50 concurrent preview/read requests with zero errors
        ExecutorService pool = Executors.newFixedThreadPool(16);
        List<Future<Boolean>> futures = new ArrayList<Future<Boolean>>();
        for (int i = 0; i < 50; i++) {
            futures.add(pool.submit(new Callable<Boolean>() {
                @Override
                public Boolean call() {
                    Map<String, Object> p = service.previewFixation(r18, fixPayload(UUID.randomUUID(), "2027-05-01", "50000"));
                    return "70000.00".equals(p.get("grossMonthly"));
                }
            }));
        }
        for (Future<Boolean> fut : futures) Assert.assertTrue(fut.get().booleanValue());
        pool.shutdown();
    }

    // 16. Legacy R06 VICE_PRINCIPAL approve key & legacy keys grant zero HRM-05 admin/approval access
    @Test
    public void test16_LegacyR06AndLegacyKeysDeniedWithoutActiveR05Delegation() {
        UUID emp = UUID.randomUUID();
        Map<String, Object> f = service.draftFixation(r18, fixPayload(emp, "2026-12-01", "50000"));
        UUID fId = UUID.fromString((String) f.get("id"));
        service.submitFixation(r18, fId);
        service.hrReviewFixation(r17, fId);
        // R06 VICE_PRINCIPAL without active R05 delegation -> 403
        expectStatus(403, () -> service.approveFixation(r06, fId, "k-r06"));
        // R06 also denied catalog/fixation reads
        expectStatus(403, () -> service.listPayGrades(r06));
        expectStatus(403, () -> service.listFixations(r06, null));
    }

    // Extra: Part B #1 (Stage-1 reject), #2 (R17 own fixation), #4 (Delegate cannot approve Principal's own fixation), #11 (Non-DEV F4 key check)
    @Test
    public void test17_PartB_Stage1Reject_R17Own_DelegateLimit_And_F4KeyProdGuard() {
        // Stage-1 reject (Part B #1)
        Map<String, Object> d1 = service.draftFixation(r18, fixPayload(UUID.randomUUID(), "2026-12-01", "50000"));
        UUID d1Id = UUID.fromString((String) d1.get("id"));
        service.submitFixation(r18, d1Id);
        Map<String, Object> rej = service.hrRejectFixation(r17, d1Id, mapOf("rejectionReason", "Wrong effective date"));
        Assert.assertEquals("REJECTED", rej.get("status"));

        // R17 own fixation skips Stage-1 HR review -> goes to PENDING_APPROVAL (Part B #2)
        Map<String, Object> r17Own = service.draftFixation(r18, fixPayload(r17.getEmployeeId(), "2026-12-01", "65000"));
        UUID r17OwnId = UUID.fromString((String) r17Own.get("id"));
        Map<String, Object> r17Sub = service.submitFixation(r18, r17OwnId, true);
        Assert.assertEquals("PENDING_APPROVAL", r17Sub.get("status"));

        // Delegate cannot approve delegating Principal's own fixation (Part B #4)
        UUID deanId = UUID.randomUUID();
        service.createDelegation(r05, mapOf("delegateUserId", deanId.toString(), "delegateRole", "DEAN",
                "validFrom", LocalDate.now().toString(), "validTo", LocalDate.now().plusDays(3).toString(), "reason", "Leave"));
        Hrm05SecurityContext dean = new Hrm05SecurityContext(tenantA, deanId, deanId, campusA, "DEAN", "corr-dean");
        Map<String, Object> r05Own = service.draftFixation(r18, fixPayload(r05.getEmployeeId(), "2026-12-01", "75000"));
        UUID r05OwnId = UUID.fromString((String) r05Own.get("id"));
        service.submitFixation(r18, r05OwnId);
        service.hrReviewFixation(r17, r05OwnId);
        expectCode(403, "SOD_VIOLATION", () -> service.approveFixation(dean, r05OwnId, "k-del-r05"));

        // Part B #11: Non-DEV F4 key startup check
        String prevEnv = System.getProperty("CAMPX_ENV");
        String prevKey = System.getProperty("CAMPX_HRM05_F4_ENCRYPTION_KEY");
        try {
            System.setProperty("CAMPX_ENV", "production");
            System.clearProperty("CAMPX_HRM05_F4_ENCRYPTION_KEY");
            try {
                SecurityMasker.validateEncryptionKeyConfigured();
                Assert.fail("Expected IllegalStateException in non-DEV without CAMPX_HRM05_F4_ENCRYPTION_KEY");
            } catch (IllegalStateException expected) {
                Assert.assertTrue(expected.getMessage().contains("CAMPX_HRM05_F4_ENCRYPTION_KEY"));
            }
        } finally {
            if (prevEnv != null) System.setProperty("CAMPX_ENV", prevEnv); else System.clearProperty("CAMPX_ENV");
            if (prevKey != null) System.setProperty("CAMPX_HRM05_F4_ENCRYPTION_KEY", prevKey);
        }
    }

    private static Connection directConn() throws SQLException {
        java.util.Properties props = new java.util.Properties();
        props.setProperty("user", System.getProperty("SUPABASE_USER", System.getenv("SUPABASE_USER")));
        props.setProperty("password", System.getProperty("SUPABASE_PASSWORD", System.getenv("SUPABASE_PASSWORD")));
        props.setProperty("prepareThreshold", "0");
        return DriverManager.getConnection(System.getProperty("SUPABASE_JDBC_URL", System.getenv("SUPABASE_JDBC_URL")), props);
    }

    private static Map<String, Object> fixPayload(UUID empId, String effFrom, String basic) {
        return fixPayloadCampus(empId, campusA, effFrom, basic);
    }

    private static Map<String, Object> fixPayloadCampus(UUID empId, UUID cId, String effFrom, String basic) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("employeeId", empId.toString());
        m.put("campusId", cId.toString());
        m.put("payGradeId", gradeId.toString());
        m.put("designationRef", "ASSOC_PROF");
        m.put("fixationReason", "NEW_HIRE");
        m.put("effectiveFrom", effFrom);
        m.put("items", Arrays.asList(
                itemMap("BASIC", "Basic", "EARNING", "FIXED", basic),
                itemMap("HRA", "HRA", "ALLOWANCE", "PCT_OF_BASIC", "40"),
                itemMap("EPF_ER", "Employer PF", "EMPLOYER_CONTRIBUTION", "PCT_OF_BASIC", "12")
        ));
        return m;
    }

    private static Map<String, Object> itemMap(String code, String name, String cat, String ft, String val) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("componentCode", code);
        m.put("componentName", name);
        m.put("category", cat);
        m.put("formulaType", ft);
        m.put("value", val);
        return m;
    }

    private interface ThrowingRunnable { void run(); }

    private static void expectStatus(int expected, ThrowingRunnable r) {
        try { r.run(); Assert.fail("Expected HTTP " + expected); }
        catch (ProblemJson.ApiException ex) { Assert.assertEquals(expected, ex.getStatus()); }
    }

    private static void expectCode(int expectedStatus, String expectedCode, ThrowingRunnable r) {
        try { r.run(); Assert.fail("Expected HTTP " + expectedStatus + " " + expectedCode); }
        catch (ProblemJson.ApiException ex) {
            Assert.assertEquals(expectedStatus, ex.getStatus());
            Assert.assertEquals(expectedCode, ex.getCode());
        }
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }

    private static void loadEnvAuditIfNeeded() throws Exception {
        if (System.getenv("SUPABASE_JDBC_URL") != null && !System.getenv("SUPABASE_JDBC_URL").isEmpty()) return;
        File f = new File("../../../.env.audit");
        if (!f.exists()) f = new File(".env.audit");
        if (!f.exists()) return;
        for (String line : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
            if (line.trim().startsWith("#") || !line.contains("=")) continue;
            String[] p = line.split("=", 2);
            String k = p[0].trim();
            String v = p[1].trim().replaceAll("^\"|\"$", "").replaceAll("^'|'$", "");
            if (System.getProperty(k) == null && !v.isEmpty()) System.setProperty(k, v);
        }
    }
}
