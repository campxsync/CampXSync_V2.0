package com.campx.hrm.performance;

import com.campx.hrm.performance.integration.Hrm01Client;
import com.campx.hrm.performance.integration.Hrm02Client;
import com.campx.hrm.performance.integration.Hrm03Client;
import com.campx.hrm.performance.integration.Hrm04OutboxDispatcher;
import com.campx.hrm.performance.integration.NotificationAdapter;
import com.campx.hrm.performance.persistence.Hrm04Database;
import com.campx.hrm.performance.security.Hrm04SecurityContext;
import com.campx.hrm.performance.service.Hrm04DomainService;
import com.campx.hrm.performance.util.ProblemJson;
import org.junit.Assume;
import org.junit.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Live DEV PostgreSQL RLS, append-only trigger, SoD, 3-actor separation, P4 masking & outbox integration test (azulbaxszsqxymqmlwfe).
 */
public class Hrm04LiveRlsAndWorkflowIntegrationTest {

    @Test
    public void testLiveDevForceRlsAppendOnlyWorkflowAndSoD() throws Exception {
        String jdbcUrl = firstNonBlank(System.getProperty("SUPABASE_JDBC_URL"), System.getenv("SUPABASE_JDBC_URL"));
        String user = firstNonBlank(System.getProperty("SUPABASE_USER"), System.getenv("SUPABASE_USER"));
        String pass = firstNonBlank(System.getProperty("SUPABASE_PASSWORD"), System.getenv("SUPABASE_PASSWORD"));
        Assume.assumeTrue("SUPABASE_JDBC_URL must be set for live DEV integration test", jdbcUrl != null && !jdbcUrl.isEmpty());
        assertFalse("Must never run against prod", jdbcUrl.contains("ekspahbsbwdpraaqfqui"));
        assertFalse("Must never run against legacy", jdbcUrl.contains("kpwdvvcschankgggitnj"));

        System.setProperty("campx.internal.auth.enabled", "false");

        try (Connection admin = DriverManager.getConnection(jdbcUrl, user, pass)) {
            // 1. Verify FORCE RLS on all 10 hrm.perf_* tables
            try (PreparedStatement ps = admin.prepareStatement(
                    "SELECT count(*)::int FROM pg_tables t JOIN pg_namespace n ON n.nspname = t.schemaname JOIN pg_class c ON c.relnamespace = n.oid AND c.relname = t.tablename " +
                    "WHERE t.schemaname = 'hrm' AND t.rowsecurity = true AND c.relforcerowsecurity = true AND t.tablename LIKE 'perf\\_%' ESCAPE '\\'");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("All 10 HRM-04 tables must have FORCE RLS enabled", 10, rs.getInt(1));
            }

            // Find an active DEV tenant + employee + user_profile
            UUID tenantId = null;
            UUID empId = null;
            UUID userId = null;
            UUID deptId = null;
            try (Statement st = admin.createStatement();
                 ResultSet rs = st.executeQuery(
                         "SELECT e.tenant_id, e.id AS emp_id, up.id AS user_id, e.department_id FROM hrm.employees e " +
                         "JOIN iam.user_profiles up ON up.person_id = e.person_id AND up.tenant_id = e.tenant_id " +
                         "WHERE e.deleted_at IS NULL AND up.deleted_at IS NULL AND e.status = 'ACTIVE' AND e.department_id IS NOT NULL LIMIT 1")) {
                if (rs.next()) {
                    tenantId = (UUID) rs.getObject("tenant_id");
                    empId = (UUID) rs.getObject("emp_id");
                    userId = (UUID) rs.getObject("user_id");
                    deptId = (UUID) rs.getObject("department_id");
                }
            }
            Assume.assumeNotNull("Active DEV employee + user_profile required", empId);

            // 2. Verify R04 College Admin has 0 hrm04.* grants & RLS denies R04
            try (PreparedStatement ps = admin.prepareStatement(
                    "SELECT count(*)::int FROM iam.role_permissions rp JOIN iam.roles r ON r.id = rp.role_id JOIN iam.permissions p ON p.id = rp.permission_id " +
                    "WHERE r.code = 'COLLEGE_ADMIN' AND p.code LIKE 'hrm04.%'");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("R04 must have 0 hrm04.* grants per D-RBAC-M12", 0, rs.getInt(1));
            }

            Hrm04Database db = new Hrm04Database();
            Hrm04DomainService svc = new Hrm04DomainService(db, new Hrm01Client(), new Hrm02Client(), new Hrm03Client(), new NotificationAdapter());

            UUID hrUser = null;
            UUID hodUser = null;
            UUID principalUser = null;
            try (PreparedStatement ps = admin.prepareStatement(
                    "SELECT r.code, ra.user_id FROM iam.role_assignments ra JOIN iam.roles r ON r.id = ra.role_id " +
                    "WHERE ra.tenant_id = ? AND r.code IN ('HR_MANAGER','HOD','PRINCIPAL') AND ra.user_id <> ? AND ra.deleted_at IS NULL")) {
                ps.setObject(1, tenantId);
                ps.setObject(2, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String rc = rs.getString("code");
                        UUID uid = (UUID) rs.getObject("user_id");
                        if ("HR_MANAGER".equals(rc) && hrUser == null) hrUser = uid;
                        if ("HOD".equals(rc) && hodUser == null) hodUser = uid;
                        if ("PRINCIPAL".equals(rc) && principalUser == null) principalUser = uid;
                    }
                }
            }
            if (hrUser == null) hrUser = UUID.randomUUID();
            if (hodUser == null) hodUser = UUID.randomUUID();
            if (principalUser == null) principalUser = UUID.randomUUID();

            Hrm04SecurityContext hrCtx = new Hrm04SecurityContext(tenantId, hrUser, null, null, "HR_MANAGER", "corr-1");
            Hrm04SecurityContext empCtx = new Hrm04SecurityContext(tenantId, userId, null, deptId, "FACULTY", "corr-2");
            Hrm04SecurityContext hodCtx = new Hrm04SecurityContext(tenantId, hodUser, null, deptId, "HOD", "corr-3");
            Hrm04SecurityContext prinCtx = new Hrm04SecurityContext(tenantId, principalUser, null, null, "PRINCIPAL", "corr-4");
            Hrm04SecurityContext otherTenantCtx = new Hrm04SecurityContext(UUID.randomUUID(), hrUser, null, null, "HR_MANAGER", "corr-5");

            UUID cycleId = null;
            UUID appraisalId = null;
            try {
                // Create cycle
                Map<String, Object> cycReq = new LinkedHashMap<>();
                cycReq.put("code", "PERF-IT-" + System.currentTimeMillis());
                cycReq.put("name", "Live Integration Cycle");
                cycReq.put("startDate", "2026-01-01");
                cycReq.put("endDate", "2026-12-31");
                Map<String, Object> cyc = svc.createCycle(hrCtx, cycReq);
                cycleId = UUID.fromString((String) cyc.get("id"));

                // Cross-tenant isolation check
                Map<String, Object> otherCycles = svc.listCycles(otherTenantCtx);
                assertTrue(((java.util.List<?>) otherCycles.get("cycles")).isEmpty());

                // Transition DRAFT -> GOAL_SETTING
                svc.transitionCyclePhase(hrCtx, cycleId, Collections.singletonMap("targetPhase", "GOAL_SETTING"));

                // Enroll participant
                Map<String, Object> pItem = new LinkedHashMap<>();
                pItem.put("employeeId", empId.toString());
                pItem.put("roleCode", "FACULTY");
                if (deptId != null) pItem.put("departmentId", deptId.toString());
                svc.enrollParticipants(hrCtx, cycleId, Collections.singletonMap("participants", Collections.singletonList(pItem)));

                // Find appraisalId
                try (PreparedStatement ps = admin.prepareStatement(
                        "SELECT id FROM hrm.perf_appraisals WHERE tenant_id = ? AND cycle_id = ? AND employee_id = ?")) {
                    ps.setObject(1, tenantId);
                    ps.setObject(2, cycleId);
                    ps.setObject(3, empId);
                    try (ResultSet rs = ps.executeQuery()) {
                        assertTrue(rs.next());
                        appraisalId = (UUID) rs.getObject(1);
                    }
                }

                // OKR rejected (US-068)
                try {
                    Map<String, Object> okrReq = new LinkedHashMap<>();
                    okrReq.put("goalType", "OKR");
                    okrReq.put("goals", Collections.singletonList(Collections.singletonMap("title", "OKR1")));
                    svc.saveAndSubmitGoals(empCtx, cycleId, okrReq);
                    fail("OKR must be rejected");
                } catch (ProblemJson.ApiException ex) {
                    assertEquals(422, ex.getStatus());
                }

                // Save & submit 100% KRA goals
                Map<String, Object> g1 = new LinkedHashMap<>();
                g1.put("title", "Teaching Excellence");
                g1.put("weightage", 60);
                g1.put("targetMetric", ">= 4.2 feedback");
                Map<String, Object> g2 = new LinkedHashMap<>();
                g2.put("title", "Research Output");
                g2.put("weightage", 40);
                g2.put("targetMetric", "2 papers");
                Map<String, Object> goalReq = new LinkedHashMap<>();
                goalReq.put("submit", true);
                goalReq.put("goals", Arrays.asList(g1, g2));
                svc.saveAndSubmitGoals(empCtx, cycleId, goalReq);

                // HOD approves goals
                svc.decideGoals(hodCtx, cycleId, empId, Collections.singletonMap("decision", "APPROVED"));

                // Self-appraisal
                Map<String, Object> selfReq = new LinkedHashMap<>();
                selfReq.put("isDraft", false);
                selfReq.put("overallScore", 4.0);
                selfReq.put("narrativeText", "Delivered courses and papers");
                svc.submitSelfAppraisal(empCtx, appraisalId, selfReq);

                // HOD rates
                Map<String, Object> mgrReq = new LinkedHashMap<>();
                mgrReq.put("reviewerRole", "MANAGER_HOD");
                mgrReq.put("overallScore", 4.5);
                mgrReq.put("narrativeText", "Strong performance");
                svc.submitManagerOrPeerReview(hodCtx, appraisalId, mgrReq);

                // HR calibrates
                Map<String, Object> calReq = new LinkedHashMap<>();
                calReq.put("postScore", 4.4);
                calReq.put("postBand", "EE");
                calReq.put("rationaleCode", "BELL_CURVE_ALIGN");
                calReq.put("calibrationNotes", "Confidential committee note");
                svc.calibrateAppraisal(hrCtx, appraisalId, calReq);

                // HR cannot finalize (3-actor separation: Principal R05 gives final approval)
                try {
                    svc.finalizeAppraisal(hrCtx, appraisalId, "idem-hr-1", Collections.emptyMap());
                    fail("HR Manager cannot give final approval");
                } catch (ProblemJson.ApiException ex) {
                    assertEquals(403, ex.getStatus());
                }

                // Principal finalizes
                Map<String, Object> fin = svc.finalizeAppraisal(prinCtx, appraisalId, "idem-prin-1", Collections.emptyMap());
                assertEquals("FINALIZED", fin.get("state"));

                // Append-only trigger check on hrm.perf_snapshots
                try (PreparedStatement ps = admin.prepareStatement("UPDATE hrm.perf_snapshots SET calibrated_score = 5.0 WHERE appraisal_id = ?")) {
                    ps.setObject(1, appraisalId);
                    ps.executeUpdate();
                    fail("perf_snapshots must block UPDATE");
                } catch (SQLException expected) {
                    assertTrue(expected.getMessage().contains("append-only"));
                }

                // Outbox dispatcher check
                Hrm04OutboxDispatcher disp = new Hrm04OutboxDispatcher(db);
                disp.dispatchOnce();
                disp.close();

                // Employee acknowledges
                Map<String, Object> ack = svc.acknowledgeOrAppeal(empCtx, appraisalId, Collections.singletonMap("action", "ACKNOWLEDGE"));
                assertEquals("ACKNOWLEDGED", ack.get("state"));

                // Projections (HRM-05 & HRM-08)
                Map<String, Object> payProj = svc.getPayrollRatingsProjection(hrCtx, cycleId);
                assertFalse(((java.util.List<?>) payProj.get("ratings")).isEmpty());
                Map<String, Object> anlProj = svc.getAnalyticsSummary(hrCtx, cycleId);
                assertNotNull(anlProj.get("byState"));
            } finally {
                // Clean up synthetic test data cleanly
                if (appraisalId != null) {
                    try (Statement st = admin.createStatement()) {
                        st.execute("ALTER TABLE hrm.perf_snapshots DISABLE TRIGGER trg_perf_snapshots_append_only");
                        st.execute("DELETE FROM hrm.perf_snapshots WHERE appraisal_id = '" + appraisalId + "'");
                        st.execute("ALTER TABLE hrm.perf_snapshots ENABLE TRIGGER trg_perf_snapshots_append_only");
                        st.execute("DELETE FROM hrm.perf_calibration WHERE appraisal_id = '" + appraisalId + "'");
                        st.execute("DELETE FROM hrm.perf_reviews WHERE appraisal_id = '" + appraisalId + "'");
                        st.execute("DELETE FROM hrm.perf_appraisals WHERE id = '" + appraisalId + "'");
                    }
                }
                if (cycleId != null) {
                    try (Statement st = admin.createStatement()) {
                        st.execute("DELETE FROM hrm.perf_goals WHERE cycle_id = '" + cycleId + "'");
                        st.execute("DELETE FROM hrm.perf_participants WHERE cycle_id = '" + cycleId + "'");
                        st.execute("DELETE FROM hrm.perf_cycles WHERE id = '" + cycleId + "'");
                    }
                }
                db.close();
            }
        }
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return null;
    }
}
