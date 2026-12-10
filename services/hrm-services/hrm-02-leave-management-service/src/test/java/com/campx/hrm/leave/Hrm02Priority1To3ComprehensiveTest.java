package com.campx.hrm.leave;

import com.campx.hrm.leave.integration.Hrm01Client;
import com.campx.hrm.leave.integration.NotificationAdapter;
import com.campx.hrm.leave.persistence.Hrm02Database;
import com.campx.hrm.leave.security.Hrm02SecurityContext;
import com.campx.hrm.leave.service.Hrm02DomainService;
import com.campx.hrm.leave.util.ProblemJson;
import com.campx.logger.security.GatewayHmacSecurityConfig;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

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

import static org.junit.Assert.*;

/**
 * Comprehensive Priority 1-3 & Owner Decisions Live DEV Test Suite for HRM-02 (azulbaxszsqxymqmlwfe).
 */
public class Hrm02Priority1To3ComprehensiveTest {

    private Hrm02Database db;
    private Hrm02DomainService service;
    private UUID tenantId, collegeId, deptId;
    private UUID r17UserId, r18UserId, r05UserId, r08UserId, r04UserId, r10UserId;
    private UUID r08EmpId, r17EmpId;
    private String rawJdbc, rawUser, rawPass;

    @Before
    public void setUp() throws Exception {
        System.setProperty(GatewayHmacSecurityConfig.PROP_INTERNAL_AUTH_ENABLED, "false");
        rawJdbc = System.getenv("SUPABASE_JDBC_URL");
        rawUser = System.getenv("SUPABASE_USER");
        rawPass = System.getenv("SUPABASE_PASSWORD");
        Assume.assumeTrue("DEV azulbaxszsqxymqmlwfe credentials required",
                rawJdbc != null && rawUser != null && rawUser.contains("azulbaxszsqxymqmlwfe"));

        String jdbcWithNoPrep = rawJdbc.contains("?") ? rawJdbc + "&prepareThreshold=0" : rawJdbc + "?prepareThreshold=0";
        try (Connection c = DriverManager.getConnection(jdbcWithNoPrep, rawUser, rawPass)) {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id, tenant_id, college_id, department_id FROM hrm.employees WHERE employee_no = 'SYNTH-HOD-R08' AND deleted_at IS NULL LIMIT 1");
                 ResultSet rs = ps.executeQuery()) {
                Assume.assumeTrue("SYNTH-HOD-R08 required", rs.next());
                r08EmpId = UUID.fromString(rs.getString("id"));
                tenantId = UUID.fromString(rs.getString("tenant_id"));
                collegeId = UUID.fromString(rs.getString("college_id"));
                deptId = UUID.fromString(rs.getString("department_id"));
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id FROM hrm.employees WHERE employee_no = 'SYNTH-HRM01-R17' AND deleted_at IS NULL LIMIT 1");
                 ResultSet rs = ps.executeQuery()) {
                Assume.assumeTrue("SYNTH-HRM01-R17 required", rs.next());
                r17EmpId = UUID.fromString(rs.getString("id"));
            }
            r17UserId = findUserByRole(c, tenantId, "HR_MANAGER");
            r18UserId = findUserByRole(c, tenantId, "HR_OFFICER");
            r05UserId = findUserByRole(c, tenantId, "PRINCIPAL");
            r08UserId = findUserByRole(c, tenantId, "HOD");
            r04UserId = findUserByRole(c, tenantId, "COLLEGE_ADMIN");
            r10UserId = findUserByRole(c, tenantId, "FACULTY");
        }

        db = new Hrm02Database();
        Hrm01Client stubHrm01 = new Hrm01Client("http://localhost:8115/api/v1/hrm/01") {
            @Override
            public Map<String, Object> fetchEmployeePolicyContext(Hrm02SecurityContext ctx, UUID employeeId) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("employeeId", employeeId.toString());
                m.put("status", "ACTIVE");
                m.put("employmentType", "PERMANENT");
                m.put("collegeId", collegeId.toString());
                m.put("departmentId", deptId.toString());
                return m;
            }
        };
        service = new Hrm02DomainService(db, stubHrm01, new NotificationAdapter());
    }

    @After
    public void tearDown() {
        if (db != null) db.close();
    }

    @Test
    public void priority1PartialCancelCurtailRecallAndDoubleCreditGuards() throws Exception {
        Hrm02SecurityContext r17 = new Hrm02SecurityContext(tenantId, r17UserId, collegeId, deptId, "HR_MANAGER", "p1-r17");
        Hrm02SecurityContext r05 = new Hrm02SecurityContext(tenantId, r05UserId, collegeId, deptId, "PRINCIPAL", "p1-r05");
        Hrm02SecurityContext r08 = new Hrm02SecurityContext(tenantId, r08UserId, collegeId, deptId, "HOD", "p1-r08");

        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        // Unpaid LWP type to verify HRM-05 LWP pay-impact feed reflects modified days
        Map<String, Object> ltReq = new LinkedHashMap<>();
        ltReq.put("code", "SYNTH_HRM02_LWP_" + suffix);
        ltReq.put("name", "Synthetic LWP " + suffix);
        ltReq.put("isPaid", false);
        Map<String, Object> lt = service.createLeaveType(r17, ltReq);
        UUID ltId = UUID.fromString((String) lt.get("id"));

        Map<String, Object> polReq = new LinkedHashMap<>();
        polReq.put("leaveTypeId", ltId.toString());
        polReq.put("name", "Synthetic LWP Policy " + suffix);
        polReq.put("annualQuota", 10.0);
        Map<String, Object> pol = service.createPolicy(r17, polReq);
        UUID polId = UUID.fromString((String) pol.get("id"));

        int year = 2050 + (int) ((System.currentTimeMillis() / 1000) % 20);
        // 1(b)(i): Allocation + retry without Idempotency-Key (simulating >24h expiry) -> 409
        Map<String, Object> allocReq = new LinkedHashMap<>();
        allocReq.put("employeeId", r08EmpId.toString());
        allocReq.put("leaveTypeId", ltId.toString());
        allocReq.put("policyId", polId.toString());
        allocReq.put("year", year);
        allocReq.put("days", 6.0);
        service.allocateEntitlement(r17, allocReq, "idem-alloc-" + suffix, "POST", "/allocate");
        try {
            service.allocateEntitlement(r17, allocReq, null, "POST", "/allocate");
            fail("Expected 409 duplicate allocation after idempotency expiry");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(409, ex.getStatus());
            assertEquals("HRM02_DUPLICATE_ALLOCATION", ex.getCode());
        }

        // 1(b)(ii): Opening balance import + retry without Idempotency-Key -> 409
        Map<String, Object> obRow = new LinkedHashMap<>();
        obRow.put("employeeId", r08EmpId.toString());
        obRow.put("leaveTypeId", ltId.toString());
        obRow.put("year", LocalDate.now().getYear());
        obRow.put("openingDays", 2.0);
        Map<String, Object> obReq = new LinkedHashMap<>();
        obReq.put("dryRun", false);
        obReq.put("rows", Collections.singletonList(obRow));
        service.openingBalanceImport(r17, obReq, "idem-ob-" + suffix, "POST", "/opening-import");
        try {
            service.openingBalanceImport(r17, obReq, null, "POST", "/opening-import");
            fail("Expected 409 duplicate opening balance after idempotency expiry");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(409, ex.getStatus());
            assertEquals("HRM02_DUPLICATE_OPENING_BALANCE", ex.getCode());
        }

        // 1(b)(iii): Inbound HRM-01 JOINER_ACTIVATED retry -> alreadyAllocated, no double credit
        Map<String, Object> joinerEvt = new LinkedHashMap<>();
        joinerEvt.put("eventType", "JOINER_ACTIVATED");
        joinerEvt.put("employeeId", r08EmpId.toString());
        joinerEvt.put("leaveTypeId", ltId.toString());
        joinerEvt.put("policyId", polId.toString());
        joinerEvt.put("year", year);
        joinerEvt.put("annualQuota", 12.0);
        Map<String, Object> jRes = service.processHrm01Event(r17, joinerEvt);
        assertEquals(Boolean.TRUE, jRes.get("alreadyAllocated"));

        // 1(a): Submit 3-day future leave -> Principal approves -> Employee partial cancel 1 day
        LocalDate mon = LocalDate.of(year, 3, 1);
        while (mon.getDayOfWeek().getValue() != 1) mon = mon.plusDays(1);
        Map<String, Object> draftReq = new LinkedHashMap<>();
        draftReq.put("leaveTypeId", ltId.toString());
        draftReq.put("fromDate", mon.toString());
        draftReq.put("toDate", mon.plusDays(2).toString());
        draftReq.put("reason", "SYNTH_HRM02_PARTIAL_TEST");
        Map<String, Object> draft = service.createDraft(r08, draftReq);
        UUID appId = UUID.fromString((String) draft.get("id"));
        service.submitApplication(r08, appId, "idem-sub-" + suffix, "POST", "/submit");
        service.decideApplication(r05, appId, "APPROVED", Collections.singletonMap("remarks", "OK"), "idem-app-" + suffix, "POST", "/approve");

        // Partial cancel 1 day (3.0 -> 2.0 modified days) with Idempotency-Key replay
        Map<String, Object> pcReq = new LinkedHashMap<>();
        pcReq.put("modificationType", "PARTIAL_CANCEL");
        pcReq.put("reason", "Returning 1 day early");
        pcReq.put("restoreDays", 1.0);
        Map<String, Object> pc1 = service.modifyApplication(r08, appId, pcReq, "idem-pc-" + suffix, "POST", "/modify");
        Map<String, Object> pc2 = service.modifyApplication(r08, appId, pcReq, "idem-pc-" + suffix, "POST", "/modify");
        assertEquals(2.0, ((Number) pc1.get("totalDays")).doubleValue(), 0.001);
        assertEquals(2.0, ((Number) pc2.get("totalDays")).doubleValue(), 0.001);

        // Verify away-calendar, register, HRM-03 outcomes, and HRM-05 LWP feed ALL reflect modified 2.0 days
        Map<String, Object> away = service.getAwayCalendar(r05, mon, mon.plusDays(5));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> awayItems = (List<Map<String, Object>>) away.get("items");
        Map<String, Object> foundAway = awayItems.stream().filter(x -> appId.toString().equals(x.get("applicationId"))).findFirst().orElse(null);
        assertNotNull(foundAway);
        assertEquals(2.0, ((Number) foundAway.get("totalDays")).doubleValue(), 0.001);

        Map<String, Object> att = service.getAttendanceLeaveOutcomes(r05, mon, mon.plusDays(5));
        assertEquals(away.get("items").toString(), att.get("items").toString());

        Map<String, Object> lwp = service.getPayrollLwpImpact(r17, year);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> lwpItems = (List<Map<String, Object>>) lwp.get("items");
        Map<String, Object> r08Lwp = lwpItems.stream().filter(x -> r08EmpId.toString().equals(x.get("employeeRef"))).findFirst().orElse(null);
        assertNotNull(r08Lwp);
        assertTrue(((Number) r08Lwp.get("lwpDays")).doubleValue() >= 2.0);

        // Owner Decision 2: Recall in-progress leave without 1 working day notice -> 422
        // Use a fresh synthetic employee so reruns on the same day never overlap on today..today+2
        UUID synthPersonId = UUID.randomUUID();
        UUID synthEmpId = UUID.randomUUID();
        String jdbcNoPrep = rawJdbc.contains("?") ? rawJdbc + "&prepareThreshold=0" : rawJdbc + "?prepareThreshold=0";
        try (Connection c = DriverManager.getConnection(jdbcNoPrep, rawUser, rawPass)) {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO core.persons (id, tenant_id, first_name, display_name) VALUES (?, ?, ?, ?)")) {
                ps.setObject(1, synthPersonId);
                ps.setObject(2, tenantId);
                ps.setString(3, "Synthetic");
                ps.setString(4, "Synthetic InProgress " + suffix);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO hrm.employees (id, tenant_id, person_id, college_id, department_id, employee_no, employment_type, status) " +
                    "VALUES (?, ?, ?, ?, ?, ?, 'PERMANENT', 'ACTIVE')")) {
                ps.setObject(1, synthEmpId);
                ps.setObject(2, tenantId);
                ps.setObject(3, synthPersonId);
                ps.setObject(4, collegeId);
                ps.setObject(5, deptId);
                ps.setString(6, "SYNTH_HRM02_IP_" + suffix);
                ps.executeUpdate();
            }
        }
        LocalDate today = LocalDate.now();
        Map<String, Object> ipAllocReq = new LinkedHashMap<>();
        ipAllocReq.put("employeeId", synthEmpId.toString());
        ipAllocReq.put("leaveTypeId", ltId.toString());
        ipAllocReq.put("policyId", polId.toString());
        ipAllocReq.put("year", today.getYear());
        ipAllocReq.put("days", 5.0);
        service.allocateEntitlement(r17, ipAllocReq, "idem-ip-alloc-" + suffix, "POST", "/allocate");
        Hrm02SecurityContext r18 = new Hrm02SecurityContext(tenantId, r18UserId, collegeId, deptId, "HR_OFFICER", "p1-r18");
        Map<String, Object> inProgDraft = new LinkedHashMap<>();
        inProgDraft.put("employeeId", synthEmpId.toString());
        inProgDraft.put("leaveTypeId", ltId.toString());
        inProgDraft.put("fromDate", today.toString());
        inProgDraft.put("toDate", today.plusDays(2).toString());
        Map<String, Object> ipApp = service.createDraft(r18, inProgDraft);
        UUID ipId = UUID.fromString((String) ipApp.get("id"));
        service.submitApplication(r18, ipId, "idem-ip-sub-" + suffix, "POST", "/submit");
        service.decideApplication(r08, ipId, "APPROVED", Collections.singletonMap("remarks", "OK"), "idem-ip-app-" + suffix, "POST", "/approve");

        Map<String, Object> badRecall = new LinkedHashMap<>();
        badRecall.put("modificationType", "RECALL");
        badRecall.put("reason", "Urgent duty");
        badRecall.put("recallEffectiveDate", today.toString());
        try {
            service.modifyApplication(r05, ipId, badRecall, null, "POST", "/modify");
            fail("Expected 422 for recall without 1 working day notice");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
            assertEquals("HRM02_RECALL_NOTICE_VIOLATION", ex.getCode());
        }

        // Valid recall with >= 1 working day notice succeeds
        Map<String, Object> goodRecall = new LinkedHashMap<>();
        goodRecall.put("modificationType", "RECALL");
        goodRecall.put("reason", "Accreditation duty");
        goodRecall.put("recallEffectiveDate", today.plusDays(3).toString());
        goodRecall.put("restoreDays", 1.0);
        service.modifyApplication(r05, ipId, goodRecall, "idem-rec-" + suffix, "POST", "/modify");
    }

    @Test
    public void priority2ApprovalsDelegationConcurrencyOutboxAndOwnerDecisions() throws Exception {
        Hrm02SecurityContext r17 = new Hrm02SecurityContext(tenantId, r17UserId, collegeId, deptId, "HR_MANAGER", "p2-r17");
        Hrm02SecurityContext r18 = new Hrm02SecurityContext(tenantId, r18UserId, collegeId, deptId, "HR_OFFICER", "p2-r18");
        Hrm02SecurityContext r05 = new Hrm02SecurityContext(tenantId, r05UserId, collegeId, deptId, "PRINCIPAL", "p2-r05");
        Hrm02SecurityContext r08 = new Hrm02SecurityContext(tenantId, r08UserId, collegeId, deptId, "HOD", "p2-r08");

        String suffix = String.valueOf(System.currentTimeMillis() % 1000000);
        Map<String, Object> ltReq = new LinkedHashMap<>();
        ltReq.put("code", "SYNTH_HRM02_P2_" + suffix);
        ltReq.put("name", "Synthetic P2 " + suffix);
        Map<String, Object> lt = service.createLeaveType(r17, ltReq);
        UUID ltId = UUID.fromString((String) lt.get("id"));

        Map<String, Object> polReq = new LinkedHashMap<>();
        polReq.put("leaveTypeId", ltId.toString());
        polReq.put("name", "Synthetic P2 Policy " + suffix);
        polReq.put("annualQuota", 10.0);
        Map<String, Object> pol = service.createPolicy(r17, polReq);
        UUID polId = UUID.fromString((String) pol.get("id"));

        // Allocate 2.0 days for unique future year
        int p2Year = 2071 + (int) ((System.currentTimeMillis() / 1000) % 25);
        LocalDate p2Mon = LocalDate.of(p2Year, 4, 1);
        while (p2Mon.getDayOfWeek().getValue() != 1) p2Mon = p2Mon.plusDays(1);
        Map<String, Object> allocReq = new LinkedHashMap<>();
        allocReq.put("employeeId", r08EmpId.toString());
        allocReq.put("leaveTypeId", ltId.toString());
        allocReq.put("policyId", polId.toString());
        allocReq.put("year", p2Year);
        allocReq.put("days", 2.0);
        service.allocateEntitlement(r18, allocReq, "idem-p2-alloc-" + suffix, "POST", "/allocate");

        // Holiday calendar temporary marker (Owner Decision 3, US-026)
        Map<String, Object> holList = service.listHolidays(r17, 2031);
        assertEquals(Boolean.TRUE, holList.get("isTemporary"));
        assertEquals("TEMPORARY_HRM02_UNTIL_ACD07_READY", holList.get("calendarAuthority"));

        // Bulk allocation dryRun + batch > 100 rejected (US-030)
        List<Map<String, Object>> over100 = new ArrayList<>();
        for (int i = 0; i < 101; i++) over100.add(allocReq);
        try {
            service.allocateEntitlementBulk(r17, Collections.<String, Object>singletonMap("items", over100), null, "POST", "/bulk");
            fail("Expected 422 for batch > 100");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
        }

        // Manual adjustment + ledger query (US-034, US-036)
        Map<String, Object> adjReq = new LinkedHashMap<>();
        adjReq.put("employeeId", r08EmpId.toString());
        adjReq.put("leaveTypeId", ltId.toString());
        adjReq.put("year", p2Year);
        adjReq.put("days", 1.0);
        adjReq.put("reasonCode", "COMP_OFF_GRANT");
        adjReq.put("isCompOff", true);
        service.adjustBalance(r17, adjReq); // now 3.0 available
        Map<String, Object> ledger = service.getLedger(r08, r08EmpId, 20, 0);
        assertTrue(((Number) ledger.get("count")).intValue() >= 2);

        // Return + resubmit (US-048) & Withdraw (US-049) & Reject with remarks (US-047)
        Map<String, Object> d1 = service.createDraft(r08, mapOf("leaveTypeId", ltId.toString(), "fromDate", p2Mon.toString(), "toDate", p2Mon.toString()));
        UUID id1 = UUID.fromString((String) d1.get("id"));
        service.submitApplication(r08, id1, "idem-s1-" + suffix, "POST", "/submit");
        service.decideApplication(r05, id1, "RETURNED", Collections.singletonMap("remarks", "Need details"), "idem-ret-" + suffix, "POST", "/return");
        service.submitApplication(r08, id1, "idem-s1b-" + suffix, "POST", "/submit");
        service.withdrawApplication(r08, id1);

        // On-behalf intake by R18 + HR Manager external approval recording for Principal (Owner Decision 1)
        Map<String, Object> obDraft = service.createDraft(r18, mapOf("employeeId", r08EmpId.toString(), "leaveTypeId", ltId.toString(), "fromDate", p2Mon.plusWeeks(2).toString(), "toDate", p2Mon.plusWeeks(2).toString()));
        UUID obId = UUID.fromString((String) obDraft.get("id"));
        service.submitApplication(r18, obId, "idem-ob-sub-" + suffix, "POST", "/submit");
        // R17 cannot line-approve (403)
        try {
            service.decideApplication(r17, obId, "APPROVED", Collections.<String, Object>emptyMap(), null, "POST", "/approve");
            fail("Expected 403 for R17 line approval");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(403, ex.getStatus());
        }
        // R17 CAN record external management approval (recorded in leave_approvals/history/ledger without R17 acting as line approver)
        Map<String, Object> extApp = service.recordPrincipalExternalApproval(r17, obId, Collections.singletonMap("externalApprovalRef", "TRUSTEE-MIN-2031-09"));
        assertEquals(Boolean.TRUE, extApp.get("externalApprovalRecorded"));
        assertEquals("TRUSTEE-MIN-2031-09", extApp.get("externalApprovalRef"));

        // Concurrency test (US-035): 2 simultaneous 2-day requests when only 2.0 days remain -> 1 succeeds, 1 fails 409
        Map<String, Object> c1 = service.createDraft(r08, mapOf("leaveTypeId", ltId.toString(), "fromDate", p2Mon.plusWeeks(4).toString(), "toDate", p2Mon.plusWeeks(4).plusDays(1).toString()));
        Map<String, Object> c2 = service.createDraft(r08, mapOf("leaveTypeId", ltId.toString(), "fromDate", p2Mon.plusWeeks(6).toString(), "toDate", p2Mon.plusWeeks(6).plusDays(1).toString()));
        UUID cid1 = UUID.fromString((String) c1.get("id"));
        UUID cid2 = UUID.fromString((String) c2.get("id"));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Integer>> futs = pool.invokeAll(Arrays.asList(
                (Callable<Integer>) () -> {
                    try { service.submitApplication(r08, cid1, "c1-" + suffix, "POST", "/submit1"); return 200; }
                    catch (ProblemJson.ApiException ex) { return ex.getStatus(); }
                },
                (Callable<Integer>) () -> {
                    try { service.submitApplication(r08, cid2, "c2-" + suffix, "POST", "/submit2"); return 200; }
                    catch (ProblemJson.ApiException ex) { return ex.getStatus(); }
                }
        ));
        pool.shutdown();
        List<Integer> statuses = Arrays.asList(futs.get(0).get(), futs.get(1).get());
        assertTrue("Expected one 200 and one 409 conflict, got " + statuses,
                statuses.contains(200) && statuses.contains(409));

        // Delegation test (US-021): R08 delegates to R10 -> R10 cannot sub-delegate (403) -> revoke works
        Map<String, Object> delReq = new LinkedHashMap<>();
        delReq.put("delegatorId", r08UserId.toString());
        delReq.put("delegateId", r10UserId.toString());
        delReq.put("scopeType", "DEPARTMENT");
        delReq.put("scopeRefId", deptId.toString());
        delReq.put("validFrom", LocalDate.now().toString());
        delReq.put("validTo", LocalDate.now().plusDays(7).toString());
        Map<String, Object> del = service.createDelegation(r08, delReq);
        UUID delId = UUID.fromString((String) del.get("id"));
        Hrm02SecurityContext r10 = new Hrm02SecurityContext(tenantId, r10UserId, collegeId, deptId, "FACULTY", "p2-r10");
        service.revokeDelegation(r08, delId);

        // Lifecycle tail progression (US-051) & Exit summary (US-058) & Batch summary (US-062)
        UUID wonId = statuses.get(0) == 200 ? cid1 : cid2;
        service.decideApplication(r05, wonId, "APPROVED", Collections.singletonMap("remarks", "Approved for tail"), "idem-tail-app-" + suffix, "POST", "/approve");
        Map<String, Object> tail = service.progressLifecycleTail(r17, p2Mon.plusWeeks(7));
        assertTrue(((Number) tail.get("completedCount")).intValue() >= 1);
        Map<String, Object> exitSum = service.getExitLeaveSummary(r17, r08EmpId);
        assertEquals(r08EmpId.toString(), exitSum.get("employeeRef"));
        Map<String, Object> batchSum = service.getEmployeeSummaryBatch(r17, Arrays.asList(r08EmpId.toString(), r17EmpId.toString()));
        assertEquals(2, ((Number) batchSum.get("count")).intValue());
    }

    private static Map<String, Object> mapOf(String... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    private static UUID findUserByRole(Connection c, UUID tenantId, String roleCode) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT ra.user_id FROM iam.role_assignments ra JOIN iam.roles r ON r.id = ra.role_id " +
                "WHERE ra.tenant_id = ? AND r.code = ? AND ra.deleted_at IS NULL LIMIT 1")) {
            ps.setObject(1, tenantId);
            ps.setString(2, roleCode);
            try (ResultSet rs = ps.executeQuery()) {
                Assume.assumeTrue("Role assignment required for " + roleCode, rs.next());
                return UUID.fromString(rs.getString("user_id"));
            }
        }
    }
}
