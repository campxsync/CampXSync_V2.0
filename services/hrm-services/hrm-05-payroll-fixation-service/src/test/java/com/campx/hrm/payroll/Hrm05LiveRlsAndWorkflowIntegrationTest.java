package com.campx.hrm.payroll;

import com.campx.hrm.payroll.integration.UpstreamClients;
import com.campx.hrm.payroll.persistence.Hrm05Database;
import com.campx.hrm.payroll.security.Hrm05SecurityContext;
import com.campx.hrm.payroll.service.Hrm05DomainService;
import com.campx.hrm.payroll.util.ProblemJson;
import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Live DEV Supabase (azulbaxszsqxymqmlwfe) FORCE RLS, SoD, R04/R08 exclusion, F4 unmask,
 * append-only snapshot trigger, FIN-06 handoff, and cross-tenant isolation integration test.
 */
public class Hrm05LiveRlsAndWorkflowIntegrationTest {

    private Hrm05Database db;
    private Hrm05DomainService service;
    private UUID tenantA;
    private UUID tenantB;
    private UUID campusA;
    private UUID hrManagerId = UUID.randomUUID();
    private UUID hrOfficerId = UUID.randomUUID();
    private UUID principalId = UUID.randomUUID();
    private UUID auditorId = UUID.randomUUID();
    private UUID r04UserId = UUID.randomUUID();
    private UUID r08UserId = UUID.randomUUID();
    private UUID fin06ClientId = UUID.randomUUID();
    private UUID targetEmpId = UUID.randomUUID();

    @Before
    public void setUp() throws Exception {
        System.setProperty("campx.internal.auth.enabled", "false");
        loadEnvAuditIfNeeded();
        String url = System.getProperty("SUPABASE_JDBC_URL", System.getenv("SUPABASE_JDBC_URL"));
        String user = System.getProperty("SUPABASE_USER", System.getenv("SUPABASE_USER"));
        Assume.assumeTrue("DEV SUPABASE_JDBC_URL required for live RLS test",
                url != null && !url.isEmpty() && (url.contains("azulbaxszsqxymqmlwfe") || (user != null && user.contains("azulbaxszsqxymqmlwfe"))));
        db = new Hrm05Database();
        service = new Hrm05DomainService(db, new UpstreamClients());

        // Fetch two real DEV tenants for authentic FK + cross-tenant RLS testing
        try (Connection conn = java.sql.DriverManager.getConnection(
                url,
                System.getProperty("SUPABASE_USER", System.getenv("SUPABASE_USER")),
                System.getProperty("SUPABASE_PASSWORD", System.getenv("SUPABASE_PASSWORD")))) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.tenants WHERE deleted_at IS NULL ORDER BY created_at ASC LIMIT 2");
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) tenantA = (UUID) rs.getObject(1);
                if (rs.next()) tenantB = (UUID) rs.getObject(1);
            }
            if (tenantB == null) tenantB = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.colleges WHERE tenant_id = ? AND deleted_at IS NULL LIMIT 1")) {
                ps.setObject(1, tenantA);
                try (ResultSet rs = ps.executeQuery()) {
                    campusA = rs.next() ? (UUID) rs.getObject(1) : UUID.randomUUID();
                }
            }
        }
    }

    @After
    public void tearDown() {
        if (db != null) db.close();
    }

    @Test
    public void test16TablesForceRlsAndFullWorkflowAndSecurityBoundaries() throws Exception {
        // 1. Verify all 16 tables have ENABLE + FORCE RLS and unclaimed authenticated returns 0 rows
        Integer forceCount = db.withUnclaimedAuthenticatedTransaction(new Hrm05Database.SqlWork<Integer>() {
            @Override
            public Integer apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*) FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace " +
                        "WHERE n.nspname = 'hrm' AND c.relrowsecurity = true AND c.relforcerowsecurity = true " +
                        "AND c.relname IN ('pay_components','pay_grades','pay_grade_templates','statutory_slabs','increment_policies'," +
                        "'salary_fixations','salary_fixation_items','statutory_profiles','tax_declaration_windows','tax_declarations'," +
                        "'pay_adjustments','approval_delegations','upstream_input_snapshots','payroll_fixation_batches','fixation_snapshots','batch_acknowledgements')");
                     ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return Integer.valueOf(rs.getInt(1));
                }
            }
        });
        Assert.assertEquals("All 16 HRM-05 tables must have FORCE RLS", Integer.valueOf(16), forceCount);

        Integer unclaimedRows = db.withUnclaimedAuthenticatedTransaction(new Hrm05Database.SqlWork<Integer>() {
            @Override
            public Integer apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM hrm.salary_fixations");
                     ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return Integer.valueOf(rs.getInt(1));
                }
            }
        });
        Assert.assertEquals("Unclaimed authenticated session must return 0 rows", Integer.valueOf(0), unclaimedRows);

        Hrm05SecurityContext r17 = new Hrm05SecurityContext(tenantA, hrManagerId, hrManagerId, campusA, "HR_MANAGER", "corr-r17");
        Hrm05SecurityContext r18 = new Hrm05SecurityContext(tenantA, hrOfficerId, hrOfficerId, campusA, "HR_OFFICER", "corr-r18");
        Hrm05SecurityContext r05 = new Hrm05SecurityContext(tenantA, principalId, principalId, campusA, "PRINCIPAL", "corr-r05");
        Hrm05SecurityContext r28 = new Hrm05SecurityContext(tenantA, auditorId, auditorId, campusA, "AUDITOR", "corr-r28");
        Hrm05SecurityContext r04 = new Hrm05SecurityContext(tenantA, r04UserId, r04UserId, campusA, "COLLEGE_ADMIN", "corr-r04");
        Hrm05SecurityContext r08 = new Hrm05SecurityContext(tenantA, r08UserId, r08UserId, campusA, "HOD", "corr-r08");
        Hrm05SecurityContext r27 = new Hrm05SecurityContext(tenantA, fin06ClientId, fin06ClientId, campusA, "SERVICE_CLIENT", "corr-r27");
        Hrm05SecurityContext r17TenantB = new Hrm05SecurityContext(tenantB, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "HR_MANAGER", "corr-b");

        String tag = UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        // 2. R17 creates Pay Grade & Statutory Slab (PT with stateCode)
        Map<String, Object> gradeReq = new LinkedHashMap<String, Object>();
        gradeReq.put("gradeCode", "G3-" + tag);
        gradeReq.put("name", "Associate Prof G3");
        gradeReq.put("designationRef", "ASSOC_PROF");
        gradeReq.put("minCtc", "600000.00");
        gradeReq.put("maxCtc", "1500000.00");
        Map<String, Object> grade = service.createPayGrade(r17, gradeReq);
        UUID gradeId = UUID.fromString((String) grade.get("id"));

        Map<String, Object> slabReq = new LinkedHashMap<String, Object>();
        slabReq.put("slabType", "PT");
        slabReq.put("stateCode", "KA");
        slabReq.put("slabVersion", "KA-PT-" + tag);
        slabReq.put("effectiveFrom", "2026-04-01");
        service.createStatutorySlab(r17, slabReq);

        // 3. R04 & R08 MUST receive 403 on all HR/admin endpoints (US-052, US-053)
        expectStatus(403, () -> service.listPayGrades(r04));
        expectStatus(403, () -> service.listPayGrades(r08));
        expectStatus(403, () -> service.listFixations(r04, null));
        expectStatus(403, () -> service.listFixations(r08, null));

        // 4. R18 drafts fixation, R18 self-approval blocked (SoD), R17 Stage-1 reviews, R05 Stage-2 approves
        Map<String, Object> fixReq = new LinkedHashMap<String, Object>();
        fixReq.put("employeeId", targetEmpId.toString());
        fixReq.put("campusId", campusA.toString());
        fixReq.put("payGradeId", gradeId.toString());
        fixReq.put("designationRef", "ASSOC_PROF");
        fixReq.put("fixationReason", "NEW_HIRE");
        fixReq.put("effectiveFrom", "2026-12-01");
        fixReq.put("items", Arrays.asList(
                itemMap("BASIC", "Basic", "EARNING", "FIXED", "50000"),
                itemMap("HRA", "HRA", "ALLOWANCE", "PCT_OF_BASIC", "40"),
                itemMap("EPF_ER", "Employer PF", "EMPLOYER_CONTRIBUTION", "PCT_OF_BASIC", "12")
        ));
        Map<String, Object> drafted = service.draftFixation(r18, fixReq);
        UUID fixId = UUID.fromString((String) drafted.get("id"));
        Assert.assertEquals("DRAFT", drafted.get("status"));

        Map<String, Object> submitted = service.submitFixation(r18, fixId);
        Assert.assertEquals("PENDING_HR_REVIEW", submitted.get("status"));

        Map<String, Object> reviewed = service.hrReviewFixation(r17, fixId);
        Assert.assertEquals("PENDING_APPROVAL", reviewed.get("status"));

        // R17 (reviewer) attempting to approve -> 403
        expectStatus(403, () -> service.approveFixation(r17, fixId, "idem-r17"));

        // R05 approves idempotently
        Map<String, Object> approved = service.approveFixation(r05, fixId, "idem-" + tag);
        Assert.assertEquals("APPROVED", approved.get("status"));
        Assert.assertNotNull(approved.get("letterDocumentRef"));

        // 5. Statutory profile rejects PAN/bank (HRM05-OD-12), masks UAN, audited unmask works
        Map<String, Object> badStat = new LinkedHashMap<String, Object>();
        badStat.put("pan", "ABCDE1234F");
        expectStatus(422, () -> service.createStatutoryProfile(r18, targetEmpId, badStat));

        Map<String, Object> goodStat = new LinkedHashMap<String, Object>();
        goodStat.put("effectiveFrom", "2026-12-01");
        goodStat.put("uan", "100987654321");
        goodStat.put("ptStateCode", "KA");
        Map<String, Object> statRes = service.createStatutoryProfile(r18, targetEmpId, goodStat);
        Assert.assertEquals("********4321", statRes.get("uanMasked"));

        Map<String, Object> unmasked = service.unmaskStatutoryProfile(r17, targetEmpId, mapOf("reason", "EPF reconciliation"));
        Assert.assertEquals("100987654321", unmasked.get("uan"));

        // 6. R04/R08 own-record self-service works (/my/fixations) while returning 0 non-self rows
        Map<String, Object> r04Self = service.getMyFixations(r04);
        Assert.assertEquals(r04UserId.toString(), r04Self.get("employeeId"));
        Assert.assertNull(r04Self.get("currentFixation")); // Does not see targetEmpId's fixation!

        // 7. R28 Auditor sees masked amounts
        Map<String, Object> auditRes = service.getAuditTrail(r28);
        Assert.assertEquals(Boolean.TRUE, auditRes.get("amountsMaskedByDefault"));

        // 8. R05-only delegation (R17 blocked 403)
        Map<String, Object> delReq = mapOf("delegateUserId", UUID.randomUUID().toString(), "delegateRole", "DEAN",
                "validFrom", LocalDate.now().toString(), "validTo", LocalDate.now().plusDays(5).toString(), "reason", "Travel");
        expectStatus(403, () -> service.createDelegation(r17, delReq));
        Map<String, Object> delCreated = service.createDelegation(r05, delReq);
        Assert.assertEquals(Boolean.TRUE, delCreated.get("isActive"));

        // 9. Batch seal, append-only trigger proof, FIN-06 paginated handoff + ack, post-ack reopen blocked
        String payPeriod = "2027-" + String.format("%02d", Integer.valueOf(1 + (Math.abs(tag.hashCode()) % 12)));
        Map<String, Object> batch = service.createBatch(r17, mapOf("campusId", campusA.toString(), "payPeriod", payPeriod, "batchType", "SUPPLEMENTARY"));
        UUID batchId = UUID.fromString((String) batch.get("id"));
        Map<String, Object> sealed = service.sealBatch(r17, batchId, "seal-" + tag);
        Assert.assertEquals("SEALED", sealed.get("status"));
        Assert.assertTrue(((Integer) sealed.get("employeeCount")).intValue() >= 1);

        // Verify RLS denies UPDATE (0 rows affected) AND append-only trigger blocks direct UPDATE with SQLState 42501
        Integer rlsUpdated = db.withTenantTransaction(r17, new Hrm05Database.SqlWork<Integer>() {
            @Override
            public Integer apply(Connection conn) throws SQLException {
                try (PreparedStatement ps = conn.prepareStatement("UPDATE hrm.fixation_snapshots SET salary_hold_flag = true WHERE batch_id = ?")) {
                    ps.setObject(1, batchId);
                    return Integer.valueOf(ps.executeUpdate());
                }
            }
        });
        Assert.assertEquals("RLS must allow 0 rows updated on fixation_snapshots", Integer.valueOf(0), rlsUpdated);

        try (Connection direct = java.sql.DriverManager.getConnection(
                System.getProperty("SUPABASE_JDBC_URL", System.getenv("SUPABASE_JDBC_URL")),
                System.getProperty("SUPABASE_USER", System.getenv("SUPABASE_USER")),
                System.getProperty("SUPABASE_PASSWORD", System.getenv("SUPABASE_PASSWORD")));
             PreparedStatement ps = direct.prepareStatement("UPDATE hrm.fixation_snapshots SET salary_hold_flag = true WHERE batch_id = ?")) {
            ps.setObject(1, batchId);
            ps.executeUpdate();
            Assert.fail("Expected append-only trigger to reject UPDATE on hrm.fixation_snapshots");
        } catch (SQLException ex) {
            Assert.assertEquals("42501", ex.getSQLState());
        }

        // FIN-06 (R27) paginated handoff & idempotent ACCEPTED ack
        Map<String, Object> handoff = service.getFin06PaginatedBatch(r27, payPeriod, campusA, "SUPPLEMENTARY", 0, 50);
        Assert.assertTrue(((Integer) handoff.get("count")).intValue() >= 1);

        Map<String, Object> ack = service.postFin06Ack(r27, batchId, "ack-" + tag, mapOf("ackStatus", "ACCEPTED", "fin06RunRef", "RUN-" + tag));
        Assert.assertEquals("ACCEPTED", ack.get("ackStatus"));
        // Post-ack reopen MUST fail 409
        expectStatus(409, () -> service.reopenBatch(r17, batchId, mapOf("reason", "Late edit")));

        // 10. Cross-tenant isolation: tenantB sees 0 of tenantA's fixations
        Map<String, Object> tenantBFix = service.listFixations(r17TenantB, null);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> bItems = (List<Map<String, Object>>) tenantBFix.get("items");
        for (Map<String, Object> row : bItems) {
            Assert.assertNotEquals("Cross-tenant leak detected!", fixId.toString(), row.get("id"));
        }
    }

    private interface ThrowingRunnable { void run(); }

    private static void expectStatus(int expected, ThrowingRunnable r) {
        try {
            r.run();
            Assert.fail("Expected HTTP " + expected);
        } catch (ProblemJson.ApiException ex) {
            Assert.assertEquals(expected, ex.getStatus());
        }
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
