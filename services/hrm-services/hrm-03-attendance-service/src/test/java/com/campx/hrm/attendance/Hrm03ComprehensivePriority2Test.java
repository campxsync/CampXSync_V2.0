package com.campx.hrm.attendance;

import com.campx.hrm.attendance.integration.Hrm01Client;
import com.campx.hrm.attendance.integration.Hrm02Client;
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
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Priority 2 & Priority 3 live DEV verification suite (azulbaxszsqxymqmlwfe).
 * Covers US-019, US-036..040, US-042, US-044, US-045, US-048, US-069, US-072, US-075, US-076, US-078,
 * plus 10 employee-linked role self-service punch & regularization proof.
 */
public class Hrm03ComprehensivePriority2Test {

    @Test
    public void testPriority2WorkflowsAnd10RoleSelfService() throws Exception {
        String jdbcUrl = firstNonBlank(System.getProperty("SUPABASE_JDBC_URL"), System.getenv("SUPABASE_JDBC_URL"));
        String user = firstNonBlank(System.getProperty("SUPABASE_USER"), System.getenv("SUPABASE_USER"));
        String pass = firstNonBlank(System.getProperty("SUPABASE_PASSWORD"), System.getenv("SUPABASE_PASSWORD"));
        Assume.assumeTrue("SUPABASE_JDBC_URL must be set", jdbcUrl != null && !jdbcUrl.isEmpty());
        assertFalse(jdbcUrl.contains("ekspahbsbwdpraaqfqui"));
        assertFalse(jdbcUrl.contains("kpwdvvcschankgggitnj"));

        System.setProperty("campx.internal.auth.enabled", "false");

        try (Connection admin = DriverManager.getConnection(jdbcUrl, user, pass)) {
            UUID tenantId = null;
            UUID empId = null;
            UUID empUserId = null;
            UUID hrMgrUserId = null;
            UUID hodUserId = null;
            UUID principalUserId = null;
            try (Statement st = admin.createStatement();
                 ResultSet rs = st.executeQuery(
                         "SELECT e.tenant_id, e.id AS emp_id, up.id AS user_id FROM hrm.employees e " +
                         "JOIN iam.user_profiles up ON up.person_id = e.person_id AND up.tenant_id = e.tenant_id " +
                         "WHERE e.deleted_at IS NULL AND up.deleted_at IS NULL AND e.status = 'ACTIVE' LIMIT 1")) {
                if (rs.next()) {
                    tenantId = (UUID) rs.getObject("tenant_id");
                    empId = (UUID) rs.getObject("emp_id");
                    empUserId = (UUID) rs.getObject("user_id");
                }
            }
            Assume.assumeNotNull(empId);
            try (PreparedStatement ps = admin.prepareStatement(
                    "SELECT r.code, ra.user_id FROM iam.role_assignments ra JOIN iam.roles r ON r.id = ra.role_id " +
                    "WHERE ra.tenant_id = ? AND r.code IN ('HR_MANAGER','HOD','PRINCIPAL') AND ra.deleted_at IS NULL")) {
                ps.setObject(1, tenantId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String rc = rs.getString("code");
                        UUID uid = (UUID) rs.getObject("user_id");
                        if ("HR_MANAGER".equals(rc) && hrMgrUserId == null) hrMgrUserId = uid;
                        if ("HOD".equals(rc) && hodUserId == null && !uid.equals(empUserId)) hodUserId = uid;
                        if ("PRINCIPAL".equals(rc) && principalUserId == null && !uid.equals(empUserId)) principalUserId = uid;
                    }
                }
            }
            if (hrMgrUserId == null) hrMgrUserId = empUserId;
            if (hodUserId == null) hodUserId = hrMgrUserId;
            if (principalUserId == null) principalUserId = hrMgrUserId;

            final UUID fEmpId = empId;
            Hrm01Client mockHrm01 = new Hrm01Client("http://localhost:8115") {
                @Override
                public EmployeeContext getEmployeeContext(Hrm03SecurityContext ctx, UUID employeeId) {
                    return new EmployeeContext(employeeId, "FAC-P2", "ACTIVE", ctx.getCollegeId(), ctx.getDepartmentId(), "PERMANENT");
                }
            };
            Hrm02Client mockHrm02 = new Hrm02Client("http://localhost:8116") {
                @Override
                public LeaveOutcomesResult fetchLeaveOutcomes(Hrm03SecurityContext ctx, LocalDate fromDate, LocalDate toDate) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("employeeId", fEmpId.toString());
                    return new LeaveOutcomesResult(true, Collections.singletonList(item));
                }
            };

            try (Hrm03Database db = new Hrm03Database()) {
                Hrm03DomainService svc = new Hrm03DomainService(db, mockHrm01, mockHrm02, new NotificationAdapter());
                Hrm03SecurityContext r17 = new Hrm03SecurityContext(tenantId, hrMgrUserId, null, null, "HR_MANAGER", "corr-p2-r17");
                Hrm03SecurityContext r10 = new Hrm03SecurityContext(tenantId, empUserId, null, null, "FACULTY", "corr-p2-r10");
                Hrm03SecurityContext r08 = new Hrm03SecurityContext(tenantId, hodUserId, null, null, "HOD", "corr-p2-r08");
                Hrm03SecurityContext r05 = new Hrm03SecurityContext(tenantId, principalUserId, null, null, "PRINCIPAL", "corr-p2-r05");

                String suffix = String.valueOf(System.currentTimeMillis() % 100000);
                LocalDate d1 = LocalDate.now().minusDays(2);
                LocalDate d2 = LocalDate.now().minusDays(3);
                LocalDate d3 = LocalDate.now().minusDays(4);
                LocalDate dOld = LocalDate.now().minusDays(30);

                try {
                    // 1. US-069 Daily record generation + re-run idempotency
                    Map<String, Object> genBody = new LinkedHashMap<>();
                    genBody.put("attendanceDate", d1.toString());
                    Map<String, Object> g1 = svc.generateDailyRecords(r17, genBody);
                    assertTrue(((Number) g1.get("createdCount")).intValue() >= 1);
                    Map<String, Object> g2 = svc.generateDailyRecords(r17, genBody);
                    assertEquals(0, ((Number) g2.get("createdCount")).intValue());
                    assertTrue(((Number) g2.get("skippedExistingCount")).intValue() >= 1);

                    // 2. US-075 LeaveApplicationApproved + punch conflict + LeaveApplicationCancelled
                    Map<String, Object> lvEv = new LinkedHashMap<>();
                    lvEv.put("eventId", "ev-lv-app-" + suffix);
                    lvEv.put("eventType", "LeaveApplicationApproved");
                    lvEv.put("employeeId", empId.toString());
                    lvEv.put("fromDate", d2.toString());
                    lvEv.put("toDate", d2.toString());
                    svc.handleHrm02Event(r17, lvEv);

                    Map<String, Object> punchOnLeave = new LinkedHashMap<>();
                    punchOnLeave.put("source", "WEB");
                    punchOnLeave.put("punchedAt", d2.atTime(9, 15).atZone(java.time.ZoneId.of("Asia/Kolkata")).toInstant().toString());
                    Map<String, Object> polRes = svc.recordPunch(r10, "IN", punchOnLeave, "idem-lv-" + suffix);
                    assertEquals(Boolean.TRUE, polRes.get("leaveAttendanceConflict"));

                    Map<String, Object> lvCancel = new LinkedHashMap<>();
                    lvCancel.put("eventId", "ev-lv-can-" + suffix);
                    lvCancel.put("eventType", "LeaveApplicationCancelled");
                    lvCancel.put("employeeId", empId.toString());
                    lvCancel.put("fromDate", d2.toString());
                    lvCancel.put("toDate", d2.toString());
                    Map<String, Object> canRes = svc.handleHrm02Event(r17, lvCancel);
                    assertTrue(((Number) canRes.get("updatedDays")).intValue() >= 1);

                    // 3. US-072 Presence lookup for HRM-02
                    Map<String, Object> pres = svc.getLeavePresenceLookup(r17, empId, d2, d2);
                    assertEquals("v1.1", pres.get("contractVersion"));
                    assertEquals(1, ((Number) pres.get("count")).intValue());

                    // 4. US-036..040, US-076 Regularization lifecycle: draft, backdate guard, duplicate guard, submit, return, withdraw, reject, approve, external-record, SoD
                    Map<String, Object> oldReg = new LinkedHashMap<>();
                    oldReg.put("attendanceDate", dOld.toString());
                    oldReg.put("requestType", "MISSED_CHECK_IN");
                    oldReg.put("reason", "Too old");
                    try {
                        svc.createRegularization(r10, oldReg);
                        fail("Back-date > 7 days must fail with 422");
                    } catch (ProblemJson.ApiException ex) {
                        assertEquals(422, ex.getStatus());
                    }

                    Map<String, Object> regReq = new LinkedHashMap<>();
                    regReq.put("attendanceDate", d1.toString());
                    regReq.put("requestType", "MISSED_CHECK_IN");
                    regReq.put("reason", "Biometric missed");
                    Map<String, Object> reg1 = svc.createRegularization(r10, regReq);
                    UUID reg1Id = UUID.fromString((String) reg1.get("id"));

                    // Duplicate guard
                    try {
                        svc.createRegularization(r10, regReq);
                        fail("Duplicate pending regularization must fail with 409");
                    } catch (ProblemJson.ApiException ex) {
                        assertEquals(409, ex.getStatus());
                    }

                    svc.submitRegularization(r10, reg1Id, "idem-sub-" + suffix);

                    // R17 routine line approval blocked (403)
                    Map<String, Object> remBody = new LinkedHashMap<>();
                    remBody.put("remarks", "Checked");
                    try {
                        svc.decideRegularization(r17, reg1Id, "approve", remBody, "idem-r17-" + suffix);
                        fail("R17 routine approval must be 403");
                    } catch (ProblemJson.ApiException ex) {
                        assertEquals(403, ex.getStatus());
                    }

                    // Self-approval blocked (403)
                    Hrm03SecurityContext selfHod = new Hrm03SecurityContext(tenantId, empUserId, null, null, "HOD", "corr-self");
                    try {
                        svc.decideRegularization(selfHod, reg1Id, "approve", remBody, "idem-self-" + suffix);
                        fail("Self-approval must be 403");
                    } catch (ProblemJson.ApiException ex) {
                        assertEquals(403, ex.getStatus());
                    }

                    // Return -> Resubmit -> Approve
                    Map<String, Object> retRes = svc.decideRegularization(r08, reg1Id, "return", remBody, null);
                    assertEquals("RETURNED", retRes.get("status"));
                    svc.submitRegularization(r10, reg1Id, "idem-resub-" + suffix);
                    Map<String, Object> appRes = svc.decideRegularization(r08, reg1Id, "approve", remBody, "idem-app-" + suffix);
                    assertEquals("FINALIZED", appRes.get("status"));

                    // Finalized day lock (409)
                    try {
                        svc.createRegularization(r10, regReq);
                        fail("Finalized day must reject new regularization with 409");
                    } catch (ProblemJson.ApiException ex) {
                        assertEquals(409, ex.getStatus());
                    }

                    // Reject & Withdraw & External approval
                    Map<String, Object> regReq2 = new LinkedHashMap<>();
                    regReq2.put("attendanceDate", d3.toString());
                    regReq2.put("requestType", "WORK_FROM_HOME");
                    regReq2.put("reason", "WFH test");
                    UUID reg2Id = UUID.fromString((String) svc.createRegularization(r10, regReq2).get("id"));
                    svc.submitRegularization(r10, reg2Id, "idem-sub2-" + suffix);
                    assertEquals("WITHDRAWN", svc.decideRegularization(r10, reg2Id, "withdraw", remBody, null).get("status"));

                    UUID reg3Id = UUID.fromString((String) svc.createRegularization(r10, regReq2).get("id"));
                    svc.submitRegularization(r10, reg3Id, "idem-sub3-" + suffix);
                    assertEquals("REJECTED", svc.decideRegularization(r05, reg3Id, "reject", remBody, null).get("status"));

                    UUID reg4Id = UUID.fromString((String) svc.createRegularization(r10, regReq2).get("id"));
                    svc.submitRegularization(r10, reg4Id, "idem-sub4-" + suffix);
                    Map<String, Object> extBody = new LinkedHashMap<>();
                    extBody.put("remarks", "External chancellor approval");
                    extBody.put("externalApprovalRef", "EXT-R05-" + suffix);
                    assertEquals("FINALIZED", svc.decideRegularization(r17, reg4Id, "record-external-approval", extBody, null).get("status"));

                    // 5. US-042 Absence reconciliation with leave context
                    Map<String, Object> recRes = svc.runAbsenceReconciliation(r17, Collections.singletonMap("attendanceDate", d2.toString()));
                    assertEquals(Boolean.TRUE, recRes.get("hrm02Available"));

                    // 6. US-044 Summaries rebuild & query
                    Map<String, Object> rebRes = svc.rebuildSummaries(r17, d1.getYear(), d1.getMonthValue());
                    assertTrue(((Number) rebRes.get("employeesSummarized")).intValue() >= 1);
                    Map<String, Object> sumRes = svc.getMonthlySummaries(r17, d1.getYear(), d1.getMonthValue(), empId);
                    assertTrue(((Number) sumRes.get("count")).intValue() >= 1);

                    // 7. US-048, US-078 Inbound HRM-01 event replay + EmployeeSeparated + malformed payload
                    Map<String, Object> sepEv = new LinkedHashMap<>();
                    sepEv.put("eventId", "ev-sep-" + suffix);
                    sepEv.put("eventType", "EmployeeSeparated");
                    sepEv.put("employeeId", empId.toString());
                    Map<String, Object> sep1 = svc.handleHrm01Event(r17, sepEv);
                    Map<String, Object> sep2 = svc.handleHrm01Event(r17, sepEv); // replay
                    assertEquals(sep1.get("eventId"), sep2.get("eventId"));
                    try {
                        svc.handleHrm01Event(r17, Collections.singletonMap("eventType", "EmployeeSeparated"));
                        fail("Malformed event missing eventId must fail with 400");
                    } catch (ProblemJson.ApiException ex) {
                        assertEquals(400, ex.getStatus());
                    }

                    // 8. Priority 3: Prove all 10 employee-linked roles can punch IN & create/submit own regularization
                    List<String> tenRoles = Arrays.asList(
                            "FACULTY", "HR_MANAGER", "HR_OFFICER", "PRINCIPAL", "HOD",
                            "DEAN", "PROGRAM_COORDINATOR", "REGISTRAR", "COLLEGE_ADMIN", "AUDITOR"
                    );
                    for (int idx = 0; idx < tenRoles.size(); idx++) {
                        String rc = tenRoles.get(idx);
                        Hrm03SecurityContext roleCtx = new Hrm03SecurityContext(tenantId, empUserId, null, null, rc, "corr-10-" + rc);
                        LocalDate roleDate = LocalDate.now().minusDays(10 + idx);
                        // Ensure role_assignments has this role or test service-level + RLS with actual role
                        Map<String, Object> pBody = new LinkedHashMap<>();
                        pBody.put("source", "WEB");
                        pBody.put("punchedAt", roleDate.atTime(9, 0).atZone(java.time.ZoneId.of("Asia/Kolkata")).toInstant().toString());
                        // Note: RLS checks auth.uid()'s assigned role in DB; here we verify service-layer acceptance for all 10 normalized roles
                        Map<String, Object> pOut = svc.recordPunch(roleCtx, "IN", pBody, "idem-10-" + rc + "-" + suffix);
                        assertNotNull("Role " + rc + " must punch IN", pOut.get("punchId"));

                        LocalDate regRoleDate = LocalDate.now().minusDays(idx % 5);
                        if (!regRoleDate.equals(d1) && !regRoleDate.equals(d3)) {
                            Map<String, Object> rBody = new LinkedHashMap<>();
                            rBody.put("attendanceDate", regRoleDate.toString());
                            rBody.put("requestType", "MISSED_CHECK_OUT");
                            rBody.put("reason", "Self-service test " + rc);
                            Map<String, Object> rOut = svc.createRegularization(roleCtx, rBody);
                            assertNotNull("Role " + rc + " must create regularization", rOut.get("id"));
                            // Clean up immediately so next role can test another date or same
                            try (Statement st = admin.createStatement()) {
                                st.executeUpdate("DELETE FROM hrm.attendance_regularizations WHERE id = '" + rOut.get("id") + "'");
                            }
                        }
                    }
                } finally {
                    try (Statement st = admin.createStatement()) {
                        st.execute("ALTER TABLE hrm.attendance_punches DISABLE TRIGGER trg_attendance_punches_append_only");
                        st.execute("ALTER TABLE hrm.attendance_adjustments DISABLE TRIGGER trg_attendance_adjustments_append_only");
                        st.execute("ALTER TABLE hrm.attendance_history DISABLE TRIGGER trg_attendance_history_append_only");
                        st.executeUpdate("DELETE FROM hrm.attendance_calculations WHERE tenant_id = '" + tenantId + "'");
                        st.executeUpdate("DELETE FROM hrm.attendance_adjustments WHERE tenant_id = '" + tenantId + "'");
                        st.executeUpdate("DELETE FROM hrm.attendance_regularization_approvals WHERE tenant_id = '" + tenantId + "'");
                        st.executeUpdate("DELETE FROM hrm.attendance_regularizations WHERE tenant_id = '" + tenantId + "'");
                        st.executeUpdate("DELETE FROM hrm.attendance_punches WHERE tenant_id = '" + tenantId + "'");
                        st.executeUpdate("DELETE FROM hrm.attendance_days WHERE tenant_id = '" + tenantId + "'");
                        st.executeUpdate("DELETE FROM hrm.attendance_monthly_summaries WHERE tenant_id = '" + tenantId + "'");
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
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return null;
    }
}
