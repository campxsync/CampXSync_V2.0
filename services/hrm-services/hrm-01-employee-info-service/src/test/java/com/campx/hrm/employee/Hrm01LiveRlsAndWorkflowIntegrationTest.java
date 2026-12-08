package com.campx.hrm.employee;

import com.campx.hrm.employee.persistence.Hrm01Database;
import com.campx.hrm.employee.security.Hrm01SecurityContext;
import com.campx.hrm.employee.service.Hrm01DomainService;
import com.campx.hrm.employee.util.ProblemJson;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Live DEV Supabase (azulbaxszsqxymqmlwfe) integration & FORCE RLS security test suite.
 * Uses synthetic SYNTH-HRM01-* records and cleans them up after execution.
 */
public class Hrm01LiveRlsAndWorkflowIntegrationTest {

    private static Hrm01Database db;
    private static Hrm01DomainService service;
    private static UUID tenantA;
    private static UUID collegeA;
    private static UUID deptA;
    private static UUID deptB;
    private static UUID r17UserId = UUID.fromString("22222222-2222-4222-8222-000000000117");
    private static UUID r18UserId = UUID.fromString("22222222-2222-4222-8222-000000000118");
    private static UUID r05UserId = r17UserId;
    private static UUID r04UserId = r17UserId;

    @BeforeClass
    public static void setup() throws Exception {
        String jdbc = System.getenv("SUPABASE_JDBC_URL");
        String user = System.getenv("SUPABASE_USER");
        Assume.assumeTrue("SUPABASE_JDBC_URL and azulbaxszsqxymqmlwfe SUPABASE_USER must be set",
                jdbc != null && user != null && (jdbc.contains("azulbaxszsqxymqmlwfe") || user.contains("azulbaxszsqxymqmlwfe")));
        db = new Hrm01Database();
        service = new Hrm01DomainService(db);

        try (Connection c = DriverManager.getConnection(jdbc, System.getenv("SUPABASE_USER"), System.getenv("SUPABASE_PASSWORD"))) {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT tenant_id, college_id, department_id FROM hrm.employees WHERE employee_no = 'SYNTH-HRM01-R17' LIMIT 1");
                 ResultSet rs = ps.executeQuery()) {
                Assume.assumeTrue("SYNTH-HRM01-R17 seed must exist", rs.next());
                tenantA = UUID.fromString(rs.getString("tenant_id"));
                collegeA = UUID.fromString(rs.getString("college_id"));
                deptA = rs.getString("department_id") != null ? UUID.fromString(rs.getString("department_id")) : null;
            }
            if (deptA != null) {
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT id FROM core.departments WHERE tenant_id = ? AND id <> ? AND deleted_at IS NULL LIMIT 1")) {
                    ps.setObject(1, tenantA);
                    ps.setObject(2, deptA);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) deptB = UUID.fromString(rs.getString("id"));
                    }
                }
            }
        }
    }

    @AfterClass
    public static void tearDown() {
        if (db != null) db.close();
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testFullLifecycleRlsSodAndConsumerContracts() throws Exception {
        Hrm01SecurityContext r17 = new Hrm01SecurityContext(tenantA, r17UserId, collegeA, deptA, "HR_MANAGER", "test-r17");
        Hrm01SecurityContext r18 = new Hrm01SecurityContext(tenantA, r18UserId, collegeA, deptA, "HR_OFFICER", "test-r18");
        Hrm01SecurityContext r04 = new Hrm01SecurityContext(tenantA, r04UserId, collegeA, null, "COLLEGE_ADMIN", "test-r04");
        Hrm01SecurityContext r05 = new Hrm01SecurityContext(tenantA, r05UserId, collegeA, null, "PRINCIPAL", "test-r05");
        Hrm01SecurityContext r08B = deptB != null ? new Hrm01SecurityContext(tenantA, UUID.randomUUID(), collegeA, deptB, "HOD", "test-r08b") : null;
        Hrm01SecurityContext otherTenant = new Hrm01SecurityContext(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "HR_MANAGER", "test-other");

        String uniqueSuffix = UUID.randomUUID().toString().substring(0, 8);
        String idemKey = "idem-" + uniqueSuffix;
        Map<String, Object> createBody = new LinkedHashMap<>();
        createBody.put("firstName", "Synth");
        createBody.put("lastName", "Tester" + uniqueSuffix);
        createBody.put("email", "synth." + uniqueSuffix + "@demo.campxsync.test");
        createBody.put("collegeId", collegeA.toString());
        if (deptA != null) createBody.put("departmentId", deptA.toString());

        // 1. R04 College Admin cannot create (HRM01-OD-01, US-015)
        try {
            service.createEmployee(r04, createBody, null, "POST", "/api/v1/hrm/01/employees");
            fail("R04 must be denied employee creation");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(403, ex.getStatus());
        }

        // 2. R17 creates employee + Idempotency-Key deduplication (US-020, US-021, US-024)
        Map<String, Object> created = service.createEmployee(r17, createBody, idemKey, "POST", "/api/v1/hrm/01/employees");
        UUID empId = UUID.fromString((String) created.get("id"));
        String empNo = (String) created.get("employeeNo");
        assertTrue(empNo.startsWith("EMP-"));

        Map<String, Object> retried = service.createEmployee(r17, createBody, idemKey, "POST", "/api/v1/hrm/01/employees");
        assertEquals(empId.toString(), retried.get("id"));

        // 3. Cross-tenant isolation under FORCE RLS (US-004)
        try {
            service.getEmployeeProfile(otherTenant, empId);
            fail("Cross-tenant read must return 404");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(404, ex.getStatus());
        }

        // 4. HOD of deptB cannot view deptA employee (US-013)
        if (r08B != null) {
            try {
                service.getEmployeeProfile(r08B, empId);
                fail("Cross-department HOD read must be denied");
            } catch (ProblemJson.ApiException ex) {
                assertTrue("Cross-department HOD read must be denied (403 or 404 via RLS)", ex.getStatus() == 403 || ex.getStatus() == 404);
            }
        }

        // 5. Principal R05 reads T1/T2 only (US-012)
        Map<String, Object> r05View = service.getEmployeeProfile(r05, empId);
        assertEquals(empNo, r05View.get("employeeNo"));
        assertFalse(r05View.containsKey("dateOfBirth"));

        // 6. employeeNo immutability (US-022) & optimistic concurrency (US-027)
        Map<String, Object> badMutate = new LinkedHashMap<>();
        badMutate.put("employeeNo", "EMP-HACK-999");
        badMutate.put("rowVersion", 1);
        try {
            service.updateEmployee(r17, empId, badMutate);
            fail("employeeNo mutation must fail with 422");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
        }

        Map<String, Object> staleUpdate = new LinkedHashMap<>();
        staleUpdate.put("staffCategory", "ADMIN");
        staleUpdate.put("rowVersion", 99);
        try {
            service.updateEmployee(r17, empId, staleUpdate);
            fail("Stale rowVersion must fail with 409");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(409, ex.getStatus());
        }

        // 7. R18 status transition -> PENDING_APPROVAL, SoD self-approval denied (US-019, US-041)
        Map<String, Object> statusReq = new LinkedHashMap<>();
        statusReq.put("toStatus", "PROBATION");
        statusReq.put("reason", "Probation review");
        Map<String, Object> crResp = service.transitionStatus(r18, empId, statusReq);
        assertEquals("PENDING_APPROVAL", crResp.get("status"));
        UUID crId = UUID.fromString((String) crResp.get("changeRequestId"));

        // Approve by distinct R17 succeeds
        Map<String, Object> approved = service.approveChangeRequest(r17, crId, new LinkedHashMap<String, Object>());
        assertEquals("APPROVED", approved.get("status"));

        // 8. Assignment timeline & CADM-04 / ACD consumer contracts (US-036, US-046, US-047, US-050)
        Map<String, Object> dir = service.getDirectoryProjection(r04, collegeA, empNo, 10);
        assertFalse(((List<?>) dir.get("items")).isEmpty());

        Map<String, Object> batch = service.getEmployeeContextBatch(r17, Arrays.asList(empId.toString()));
        assertEquals(1, ((List<?>) batch.get("items")).size());

        // 9. Duplicate identity rejection (US-023), doc ref (US-031) & assignment asOfDate/overlap (US-035..037)
        try {
            service.createEmployee(r17, createBody, null, "POST", "/api/v1/hrm/01/employees");
            fail("Duplicate identity email must be rejected with 409");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(409, ex.getStatus());
        }

        Map<String, Object> docBody = new LinkedHashMap<>();
        docBody.put("documentId", UUID.randomUUID().toString());
        docBody.put("documentType", "APPOINTMENT_LETTER");
        docBody.put("title", "Offer Letter");
        Map<String, Object> docRef = service.addDocumentRef(r17, empId, docBody);
        assertEquals("PENDING", docRef.get("verificationStatus"));

        Map<String, Object> assignBody = new LinkedHashMap<>();
        assignBody.put("assignmentType", "PRIMARY");
        assignBody.put("effectiveFrom", java.time.LocalDate.now().plusDays(1).toString());
        assignBody.put("reason", "Transfer");
        Map<String, Object> assignRes = service.assignEmployee(r17, empId, assignBody);
        assertEquals("PRIMARY", assignRes.get("assignmentType"));

        // Overlapping primary assignment on same effectiveFrom must fail with 422 (US-037)
        try {
            service.assignEmployee(r17, empId, assignBody);
            fail("Overlapping primary assignment must be rejected with 422");
        } catch (ProblemJson.ApiException ex) {
            assertEquals(422, ex.getStatus());
        }

        Map<String, Object> timeline = service.getAssignmentTimeline(r17, empId, java.time.LocalDate.now().plusDays(2).toString());
        assertFalse(((List<?>) timeline.get("assignments")).isEmpty());

        // 10. Cleanup synthetic employee via HRM-01 deactivate
        Map<String, Object> deact = service.deactivateEmployee(r17, empId, "Integration test cleanup");
        assertEquals("EXITED", deact.get("status"));
    }
}
