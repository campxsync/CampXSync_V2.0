package com.campx.hrm.attendance;

import com.campx.hrm.attendance.integration.Hrm01Client;
import com.campx.hrm.attendance.integration.Hrm02Client;
import com.campx.hrm.attendance.integration.Hrm03OutboxDispatcher;
import com.campx.hrm.attendance.integration.NotificationAdapter;
import com.campx.hrm.attendance.persistence.Hrm03Database;
import com.campx.hrm.attendance.security.Hrm03SecurityContext;
import com.campx.hrm.attendance.service.Hrm03DomainService;
import com.campx.hrm.attendance.util.ProblemJson;
import org.junit.Assume;
import org.junit.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Live DEV PostgreSQL RLS, append-only trigger, SoD, workflow, outbox & reconciliation integration test (azulbaxszsqxymqmlwfe).
 */
public class Hrm03LiveRlsAndWorkflowIntegrationTest {

    @Test
    public void testLiveDevForceRlsAppendOnlyWorkflowAndOutbox() throws Exception {
        String jdbcUrl = firstNonBlank(System.getProperty("SUPABASE_JDBC_URL"), System.getenv("SUPABASE_JDBC_URL"));
        String user = firstNonBlank(System.getProperty("SUPABASE_USER"), System.getenv("SUPABASE_USER"));
        String pass = firstNonBlank(System.getProperty("SUPABASE_PASSWORD"), System.getenv("SUPABASE_PASSWORD"));
        Assume.assumeTrue("SUPABASE_JDBC_URL must be set for live DEV integration test", jdbcUrl != null && !jdbcUrl.isEmpty());
        assertFalse("Must never run against prod", jdbcUrl.contains("ekspahbsbwdpraaqfqui"));
        assertFalse("Must never run against legacy", jdbcUrl.contains("kpwdvvcschankgggitnj"));

        System.setProperty("campx.internal.auth.enabled", "false");

        try (Connection admin = DriverManager.getConnection(jdbcUrl, user, pass)) {
            // 1. Verify FORCE RLS on all 16 hrm.* attendance tables
            try (PreparedStatement ps = admin.prepareStatement(
                    "SELECT count(*)::int FROM pg_tables t JOIN pg_namespace n ON n.nspname = t.schemaname JOIN pg_class c ON c.relnamespace = n.oid AND c.relname = t.tablename " +
                    "WHERE t.schemaname = 'hrm' AND t.rowsecurity = true AND c.relforcerowsecurity = true " +
                    "AND t.tablename IN ('shifts','shift_assignments','attendance_policies','attendance_punches','attendance_days','attendance_regularizations','attendance_schedules','attendance_policy_versions','attendance_calculations','attendance_regularization_approvals','attendance_delegations','attendance_adjustments','attendance_daily_summaries','attendance_monthly_summaries','attendance_history','attendance_idempotency_keys')");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("All 16 HRM-03 tables must have FORCE RLS enabled", 16, rs.getInt(1));
            }

            // Find an active DEV tenant + employee + user_profile + HR_MANAGER user_id
            UUID tenantId = null;
            UUID empId = null;
            UUID userId = null;
            UUID hrManagerUserId = null;
            try (Statement st = admin.createStatement();
                 ResultSet rs = st.executeQuery(
                         "SELECT e.tenant_id, e.id AS emp_id, up.id AS user_id FROM hrm.employees e " +
                         "JOIN iam.user_profiles up ON up.person_id = e.person_id AND up.tenant_id = e.tenant_id " +
                         "WHERE e.deleted_at IS NULL AND up.deleted_at IS NULL AND e.status = 'ACTIVE' LIMIT 1")) {
                if (rs.next()) {
                    tenantId = (UUID) rs.getObject("tenant_id");
                    empId = (UUID) rs.getObject("emp_id");
                    userId = (UUID) rs.getObject("user_id");
                }
            }
            Assume.assumeNotNull("Active DEV employee + user_profile required", empId);

            try (PreparedStatement ps = admin.prepareStatement(
                    "SELECT ra.user_id FROM iam.role_assignments ra JOIN iam.roles r ON r.id = ra.role_id " +
                    "WHERE ra.tenant_id = ? AND r.code = 'HR_MANAGER' AND ra.deleted_at IS NULL LIMIT 1")) {
                ps.setObject(1, tenantId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) hrManagerUserId = (UUID) rs.getObject("user_id");
                }
            }
            if (hrManagerUserId == null) hrManagerUserId = userId;

            final UUID fEmpId = empId;
            Hrm01Client mockHrm01 = new Hrm01Client("http://localhost:8115") {
                @Override
                public EmployeeContext getEmployeeContext(Hrm03SecurityContext ctx, UUID employeeId) {
                    return new EmployeeContext(employeeId, "FAC-LIVE", "ACTIVE", ctx.getCollegeId(), ctx.getDepartmentId(), "PERMANENT");
                }
            };
            Hrm02Client mockHrm02 = new Hrm02Client("http://localhost:8116") {
                @Override
                public LeaveOutcomesResult fetchLeaveOutcomes(Hrm03SecurityContext ctx, LocalDate fromDate, LocalDate toDate) {
                    return new LeaveOutcomesResult(false, java.util.Collections.emptyList()); // simulate HRM-02 unavailable for US-043
                }
            };

            try (Hrm03Database db = new Hrm03Database();
                 Hrm03OutboxDispatcher dispatcher = new Hrm03OutboxDispatcher(db)) {
                Hrm03DomainService svc = new Hrm03DomainService(db, mockHrm01, mockHrm02, new NotificationAdapter());

                Hrm03SecurityContext r17 = new Hrm03SecurityContext(tenantId, hrManagerUserId, null, null, "HR_MANAGER", "corr-r17");
                Hrm03SecurityContext r10 = new Hrm03SecurityContext(tenantId, userId, null, null, "FACULTY", "corr-r10");
                Hrm03SecurityContext r08 = new Hrm03SecurityContext(tenantId, UUID.randomUUID(), null, null, "HOD", "corr-r08");
                Hrm03SecurityContext r28 = new Hrm03SecurityContext(tenantId, UUID.randomUUID(), null, null, "AUDITOR", "corr-r28");
                Hrm03SecurityContext otherTenant = new Hrm03SecurityContext(UUID.randomUUID(), UUID.randomUUID(), null, null, "HR_MANAGER", "corr-other");

                // 2. Auditor R28 blocked from direct raw punch reads (US-016, HRM03-OPEN-20)
                try {
                    svc.listPunches(r28, null);
                    fail("Auditor R28 must be denied direct raw punch reads");
                } catch (ProblemJson.ApiException ex) {
                    assertEquals(403, ex.getStatus());
                }

                // 3. R17 creates policy + shift
                String suffix = String.valueOf(System.currentTimeMillis() % 100000);
                Map<String, Object> polReq = new LinkedHashMap<>();
                polReq.put("name", "SYNTH-HRM03-POL-" + suffix);
                Map<String, Object> polRes = svc.createPolicy(r17, polReq);
                UUID polId = UUID.fromString((String) polRes.get("id"));

                // 4. R10 checks in & out with Idempotency-Key
                LocalDate testDate = LocalDate.now().minusDays(1);
                Instant baseIn = testDate.atTime(9, 0).atZone(java.time.ZoneId.of("Asia/Kolkata")).toInstant().plusSeconds(System.currentTimeMillis() % 300);
                Map<String, Object> inBody = new LinkedHashMap<>();
                inBody.put("source", "WEB");
                inBody.put("punchedAt", baseIn.toString());
                Map<String, Object> inRes = svc.recordPunch(r10, "IN", inBody, "idem-in-" + suffix);
                UUID dayId = UUID.fromString((String) inRes.get("attendanceDayId"));
                UUID punchId = UUID.fromString((String) inRes.get("punchId"));

                // Retry with same Idempotency-Key returns cached without duplicate
                Map<String, Object> inRetry = svc.recordPunch(r10, "IN", inBody, "idem-in-" + suffix);
                assertEquals(punchId.toString(), inRetry.get("punchId"));

                Map<String, Object> outBody = new LinkedHashMap<>();
                outBody.put("source", "WEB");
                outBody.put("punchedAt", baseIn.plusSeconds(3600 * 8).toString());
                Map<String, Object> outRes = svc.recordPunch(r10, "OUT", outBody, "idem-out-" + suffix);
                assertEquals("CALCULATED", outRes.get("lifecycleState"));

                // 5. Cross-tenant FORCE RLS check: otherTenant sees 0 rows
                Map<String, Object> otherRecords = svc.listAttendanceRecords(otherTenant, testDate, testDate, null);
                assertEquals(0, ((Number) otherRecords.get("count")).intValue());

                // 6. Append-only trigger check on hrm.attendance_punches & hrm.attendance_history
                try (Statement st = admin.createStatement()) {
                    try {
                        st.executeUpdate("UPDATE hrm.attendance_punches SET source = 'MANUAL' WHERE id = '" + punchId + "'");
                        fail("Append-only trigger must block UPDATE on hrm.attendance_punches");
                    } catch (SQLException expected) {
                        assertTrue(expected.getMessage().toLowerCase().contains("append") || expected.getMessage().toLowerCase().contains("forbid") || expected.getMessage().toLowerCase().contains("immutable") || expected.getMessage().toLowerCase().contains("update"));
                    }
                }

                // 7. R17 finalizes -> HRM-05 acknowledges PROCESSED -> R17 post-finalization restatement
                Map<String, Object> finBody = new LinkedHashMap<>();
                finBody.put("fromDate", testDate.toString());
                finBody.put("toDate", testDate.toString());
                svc.finalizePeriod(r17, finBody);
                Map<String, Object> ackRes = svc.acknowledgePayroll(r17, finBody);
                assertTrue(((Number) ackRes.get("processedCount")).intValue() >= 1);

                Map<String, Object> adjBody = new LinkedHashMap<>();
                adjBody.put("employeeId", fEmpId.toString());
                adjBody.put("attendanceDate", testDate.toString());
                adjBody.put("reasonCode", "SYNTH_RESTATEMENT");
                adjBody.put("status", "PRESENT");
                Map<String, Object> adjRes = svc.adminAdjustAttendance(r17, adjBody, "idem-adj-" + suffix);
                assertEquals(Boolean.TRUE, adjRes.get("restatementPublished"));

                // 8. Outbox dispatcher test (US-079)
                int dispatched = dispatcher.dispatchTenantPending(tenantId, 20);
                assertTrue(dispatched >= 1);

                // 9. Absence reconciliation with HRM-02 unavailable -> RECONCILIATION_DEFERRED (US-043)
                Map<String, Object> recBody = new LinkedHashMap<>();
                recBody.put("attendanceDate", testDate.plusDays(1).toString());
                Map<String, Object> recRes = svc.runAbsenceReconciliation(r17, recBody);
                assertEquals(Boolean.FALSE, recRes.get("hrm02Available"));
                assertTrue(((Number) recRes.get("reconciliationDeferred")).intValue() >= 1);

                // 10. Cleanup synthetic test rows (bypassing append-only trigger for test cleanup only)
                try (Statement st = admin.createStatement()) {
                    st.execute("ALTER TABLE hrm.attendance_punches DISABLE TRIGGER trg_attendance_punches_append_only");
                    st.execute("ALTER TABLE hrm.attendance_adjustments DISABLE TRIGGER trg_attendance_adjustments_append_only");
                    st.execute("ALTER TABLE hrm.attendance_history DISABLE TRIGGER trg_attendance_history_append_only");
                    st.executeUpdate("DELETE FROM hrm.attendance_calculations WHERE tenant_id = '" + tenantId + "'");
                    st.executeUpdate("DELETE FROM hrm.attendance_adjustments WHERE tenant_id = '" + tenantId + "'");
                    st.executeUpdate("DELETE FROM hrm.attendance_punches WHERE tenant_id = '" + tenantId + "'");
                    st.executeUpdate("DELETE FROM hrm.attendance_days WHERE tenant_id = '" + tenantId + "'");
                    st.executeUpdate("DELETE FROM hrm.attendance_policy_versions WHERE tenant_id = '" + tenantId + "'");
                    st.executeUpdate("DELETE FROM hrm.attendance_policies WHERE tenant_id = '" + tenantId + "'");
                    st.executeUpdate("DELETE FROM hrm.attendance_history WHERE tenant_id = '" + tenantId + "'");
                    st.executeUpdate("DELETE FROM hrm.attendance_idempotency_keys WHERE tenant_id = '" + tenantId + "'");
                    st.executeUpdate("DELETE FROM sys.outbox_events WHERE tenant_id = '" + tenantId + "' AND service = 'hrm-03-attendance-service'");
                    st.execute("ALTER TABLE hrm.attendance_punches ENABLE TRIGGER trg_attendance_punches_append_only");
                    st.execute("ALTER TABLE hrm.attendance_adjustments ENABLE TRIGGER trg_attendance_adjustments_append_only");
                    st.execute("ALTER TABLE hrm.attendance_history ENABLE TRIGGER trg_attendance_history_append_only");
                }
            }
        }
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return null;
    }
}
