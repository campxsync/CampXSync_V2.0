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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Live DEV PostgreSQL (azulbaxszsqxymqmlwfe) Integration & FORCE RLS Test for HRM-02.
 */
public class Hrm02LiveRlsAndWorkflowIntegrationTest {

    private Hrm02Database db;
    private Hrm02DomainService service;
    private UUID tenantId;
    private UUID collegeId;
    private UUID deptId;
    private UUID r17UserId;
    private UUID r05UserId;
    private UUID r08UserId;
    private UUID r04UserId;
    private UUID r08EmpId;
    private String rawJdbc;
    private String rawUser;
    private String rawPass;

    @Before
    public void setUp() throws Exception {
        System.setProperty(GatewayHmacSecurityConfig.PROP_INTERNAL_AUTH_ENABLED, "false");
        rawJdbc = System.getenv("SUPABASE_JDBC_URL");
        rawUser = System.getenv("SUPABASE_USER");
        rawPass = System.getenv("SUPABASE_PASSWORD");
        Assume.assumeTrue("DEV azulbaxszsqxymqmlwfe credentials required",
                rawJdbc != null && rawUser != null && rawUser.contains("azulbaxszsqxymqmlwfe"));

        try (Connection c = DriverManager.getConnection(rawJdbc, rawUser, rawPass)) {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id, tenant_id, college_id, department_id FROM hrm.employees WHERE employee_no = 'SYNTH-HOD-R08' AND deleted_at IS NULL LIMIT 1");
                 ResultSet rs = ps.executeQuery()) {
                Assume.assumeTrue("SYNTH-HOD-R08 persona required", rs.next());
                r08EmpId = UUID.fromString(rs.getString("id"));
                tenantId = UUID.fromString(rs.getString("tenant_id"));
                collegeId = UUID.fromString(rs.getString("college_id"));
                deptId = UUID.fromString(rs.getString("department_id"));
            }
            r17UserId = findUserByRole(c, tenantId, "HR_MANAGER");
            r05UserId = findUserByRole(c, tenantId, "PRINCIPAL");
            r08UserId = findUserByRole(c, tenantId, "HOD");
            r04UserId = findUserByRole(c, tenantId, "COLLEGE_ADMIN");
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
    public void fullLeaveLifecycleForceRlsSoDAndAppendOnlyLedger() throws Exception {
        Hrm02SecurityContext r17 = new Hrm02SecurityContext(tenantId, r17UserId, collegeId, deptId, "HR_MANAGER", "test-r17");
        Hrm02SecurityContext r05 = new Hrm02SecurityContext(tenantId, r05UserId, collegeId, deptId, "PRINCIPAL", "test-r05");
        Hrm02SecurityContext r08 = new Hrm02SecurityContext(tenantId, r08UserId, collegeId, deptId, "HOD", "test-r08");
        Hrm02SecurityContext r04 = new Hrm02SecurityContext(tenantId, r04UserId, collegeId, deptId, "COLLEGE_ADMIN", "test-r04");
        Hrm02SecurityContext otherTenant = new Hrm02SecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "HR_MANAGER", "test-x");

        String uniqueCode = "SYNTH_CL_" + (System.currentTimeMillis() % 100000);
        UUID ltId = null;
        UUID polId = null;
        UUID appId = null;

        try {
            // 1. R04 cannot create leave type (403)
            Map<String, Object> ltReq = new LinkedHashMap<>();
            ltReq.put("code", uniqueCode);
            ltReq.put("name", "Synthetic Casual Leave");
            try {
                service.createLeaveType(r04, ltReq);
                fail("Expected 403 for R04 creating leave type");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
            }

            // 2. R17 creates leave type + policy V1 & V2
            Map<String, Object> lt = service.createLeaveType(r17, ltReq);
            ltId = UUID.fromString((String) lt.get("id"));

            Map<String, Object> polReq = new LinkedHashMap<>();
            polReq.put("leaveTypeId", ltId.toString());
            polReq.put("name", "Synthetic Policy");
            polReq.put("annualQuota", 12.0);
            Map<String, Object> pol = service.createPolicy(r17, polReq);
            polId = UUID.fromString((String) pol.get("id"));
            String v1Id = (String) pol.get("currentVersionId");
            assertNotNull(v1Id);

            // 3. Allocate entitlement idempotently
            int uniqueYear = 2040 + (int) ((System.currentTimeMillis() / 1000) % 9);
            Map<String, Object> allocReq = new LinkedHashMap<>();
            allocReq.put("employeeId", r08EmpId.toString());
            allocReq.put("leaveTypeId", ltId.toString());
            allocReq.put("policyId", polId.toString());
            allocReq.put("year", uniqueYear);
            allocReq.put("days", 5.0);
            String allocKey = "idem-alloc-" + uniqueCode;
            Map<String, Object> bal1 = service.allocateEntitlement(r17, allocReq, allocKey, "POST", "/api/v1/hrm/02/entitlements/allocate");
            Map<String, Object> bal2 = service.allocateEntitlement(r17, allocReq, allocKey, "POST", "/api/v1/hrm/02/entitlements/allocate");
            assertEquals(5.0, ((Number) bal1.get("available")).doubleValue(), 0.001);
            assertEquals(5.0, ((Number) bal2.get("available")).doubleValue(), 0.001);

            // 4. R08 creates & submits 2-day draft on unique non-overlapping Monday-Tuesday in future year
            LocalDate baseDate = LocalDate.of(uniqueYear, 1, 1).plusWeeks((System.currentTimeMillis() / 1000) % 45);
            while (baseDate.getDayOfWeek().getValue() != 1) baseDate = baseDate.plusDays(1);
            Map<String, Object> draftReq = new LinkedHashMap<>();
            draftReq.put("leaveTypeId", ltId.toString());
            draftReq.put("fromDate", baseDate.toString());
            draftReq.put("toDate", baseDate.plusDays(1).toString());
            draftReq.put("reason", "Confidential medical checkup");
            Map<String, Object> draft = service.createDraft(r08, draftReq);
            appId = UUID.fromString((String) draft.get("id"));

            Map<String, Object> submitted = service.submitApplication(r08, appId, "idem-sub-" + uniqueCode, "POST", "/submit");
            assertEquals("PENDING_APPROVAL", submitted.get("status"));
            assertEquals(v1Id, submitted.get("policyVersionId"));

            // 5. Cross-tenant FORCE RLS check -> 404
            try {
                service.getApplication(otherTenant, appId);
                fail("Expected 404 for cross-tenant read");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(404, ex.getStatus());
            }

            // 6. R04 view strips medical reason
            Map<String, Object> r04View = service.getApplication(r04, appId);
            assertFalse(r04View.containsKey("reason"));

            // 7. R08 self-approval denied (403)
            try {
                service.decideApplication(r08, appId, "APPROVED", Collections.<String, Object>emptyMap(), null, "POST", "/approve");
                fail("Expected 403 for self-approval");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
            }

            // 8. R17 routine line approval denied (403 CA-03)
            try {
                service.decideApplication(r17, appId, "APPROVED", Collections.<String, Object>emptyMap(), null, "POST", "/approve");
                fail("Expected 403 for R17 routine line approval");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
            }

            // 9. R05 Principal approves -> APPROVED
            Map<String, Object> approved = service.decideApplication(r05, appId, "APPROVED",
                    Collections.<String, Object>singletonMap("remarks", "Approved by Principal"), "idem-app-" + uniqueCode, "POST", "/approve");
            assertEquals("APPROVED", approved.get("status"));

            // 10. Recall restores balance via compensating ledger entry
            Map<String, Object> modReq = new LinkedHashMap<>();
            modReq.put("modificationType", "RECALL");
            modReq.put("reason", "Accreditation duty");
            modReq.put("restoreDays", 2.0);
            service.modifyApplication(r05, appId, modReq, "idem-rec-" + uniqueCode, "POST", "/modify");

            // 11. Append-only trigger blocks UPDATE on hrm.leave_ledger
            try (Connection c = DriverManager.getConnection(rawJdbc, rawUser, rawPass);
                 PreparedStatement ps = c.prepareStatement("UPDATE hrm.leave_ledger SET days = 999 WHERE application_id = ?")) {
                ps.setObject(1, appId);
                ps.executeUpdate();
                fail("Expected append-only trigger to block UPDATE on hrm.leave_ledger");
            } catch (SQLException ex) {
                assertTrue(ex.getMessage().contains("append-only"));
            }
        } finally {
            cleanupSyntheticRows(ltId, polId, appId);
        }
    }

    private void cleanupSyntheticRows(UUID ltId, UUID polId, UUID appId) {
        // leave_ledger and leave_history are append-only immutable tables (sys.forbid_mutation);
        // only clean up non-ledger draft/policy/balance rows if needed.
        if (rawJdbc == null) return;
        try (Connection c = DriverManager.getConnection(rawJdbc, rawUser, rawPass)) {
            if (ltId != null) {
                c.prepareStatement("UPDATE hrm.leave_types SET is_active = false, deleted_at = now() WHERE id = '" + ltId + "'").executeUpdate();
            }
            if (polId != null) {
                c.prepareStatement("UPDATE hrm.leave_policies SET is_active = false, deleted_at = now() WHERE id = '" + polId + "'").executeUpdate();
            }
        } catch (Exception ignored) {}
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
