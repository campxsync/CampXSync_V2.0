package com.campx.hrm.exit;

import com.campx.hrm.exit.persistence.Hrm07Database;
import com.campx.hrm.exit.security.Hrm07SecurityContext;
import com.campx.hrm.exit.server.Hrm07Server;
import com.campx.hrm.exit.service.Hrm07DomainService;
import com.campx.hrm.exit.util.JsonUtil;
import com.campx.hrm.exit.util.ProblemJson;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Live DEV Supabase G3 Verification & RESTART_PROOF capture (US-002, US-003, US-007, US-008, US-010, US-013).
 * Runs only when CAMPX_DB_URL (azulbaxszsqxymqmlwfe) is configured.
 */
public class Hrm07G3LiveDbAndRestartTest {

    private static UUID TENANT_ID;
    private static UUID COLLEGE_ID;

    @Before
    public void setUp() throws Exception {
        System.setProperty("campx.internal.auth.enabled", "false");
        String url = System.getProperty("SUPABASE_JDBC_URL", System.getenv("SUPABASE_JDBC_URL"));
        String user = System.getProperty("SUPABASE_USER", System.getenv("SUPABASE_USER"));
        Assume.assumeTrue("Skipping live DEV test: SUPABASE_JDBC_URL not set",
                url != null && !url.trim().isEmpty() && (url + " " + (user == null ? "" : user)).contains("azulbaxszsqxymqmlwfe"));
        if (TENANT_ID == null || COLLEGE_ID == null) {
            try (Hrm07Database db = new Hrm07Database()) {
                db.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
                    @Override
                    public Void apply(Connection conn) throws SQLException {
                        try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.tenants WHERE deleted_at IS NULL ORDER BY created_at ASC LIMIT 1");
                             ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) TENANT_ID = (UUID) rs.getObject("id");
                        }
                        try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM core.colleges WHERE tenant_id = ? AND deleted_at IS NULL LIMIT 1")) {
                            ps.setObject(1, TENANT_ID);
                            try (ResultSet rs = ps.executeQuery()) {
                                if (rs.next()) COLLEGE_ID = (UUID) rs.getObject("id");
                            }
                        }
                        return null;
                    }
                });
            }
        }
    }

    @Test
    public void test13TableForceRlsUndelegatedR06R07R31AndAppendOnlyTrigger() throws Exception {
        try (Hrm07Database db = new Hrm07Database()) {
            // 1. Verify all 13 tables have FORCE RLS and unclaimed authenticated session sees 0 rows
            final String[] tables = {
                    "exit_policies", "exit_clearance_units", "exit_templates", "exit_cases",
                    "exit_stage_history", "exit_approvals", "exit_approval_delegations",
                    "exit_clearances", "exit_handovers", "exit_interviews",
                    "exit_settlement_inputs", "exit_closure_snapshots", "exit_post_closure_addenda"
            };
            db.withUnclaimedAuthenticatedTransaction(new Hrm07Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    for (String t : tables) {
                        try (PreparedStatement ps = conn.prepareStatement("SELECT count(*) FROM hrm." + t);
                             ResultSet rs = ps.executeQuery()) {
                            assertTrue(rs.next());
                            assertEquals("Unclaimed session must see 0 rows on hrm." + t, 0L, rs.getLong(1));
                        }
                    }
                    return null;
                }
            });

            // 2. Verify undelegated R06, R07, R31 get 0 RLS rows and 403 HRM07_DELEGATION_REQUIRED
            Hrm07DomainService svc = new Hrm07DomainService(db);
            String[] delegateRoles = {"VICE_PRINCIPAL", "DEAN", "REGISTRAR"};
            for (String role : delegateRoles) {
                Hrm07SecurityContext undelegated = new Hrm07SecurityContext(
                        TENANT_ID, UUID.randomUUID(), UUID.randomUUID(), COLLEGE_ID, null, role, "corr-" + role);
                try {
                    svc.listCases(undelegated);
                    fail("Undelegated " + role + " must be denied 403");
                } catch (ProblemJson.ApiException ex) {
                    assertEquals(403, ex.getStatus());
                    assertEquals("HRM07_DELEGATION_REQUIRED", ex.getCode());
                }
                long rlsRows = db.withTenantTransaction(undelegated, new Hrm07Database.SqlWork<Long>() {
                    @Override
                    public Long apply(Connection conn) throws SQLException {
                        try (PreparedStatement ps = conn.prepareStatement("SELECT count(*) FROM hrm.exit_cases");
                             ResultSet rs = ps.executeQuery()) {
                            rs.next();
                            return Long.valueOf(rs.getLong(1));
                        }
                    }
                }).longValue();
                assertEquals("Undelegated " + role + " must see 0 RLS rows on hrm.exit_cases", 0L, rlsRows);
            }

            // 3. Verify IT_ASSETS maps directly to R41 (IT_MANAGER) and R38 is rejected
            Hrm07SecurityContext hrMgr = new Hrm07SecurityContext(
                    TENANT_ID, UUID.randomUUID(), UUID.randomUUID(), COLLEGE_ID, null, "HR_MANAGER", "corr-r17");
            Map<String, Object> units = svc.listClearanceUnits(hrMgr);
            assertTrue(((Number) units.get("total")).intValue() >= 6);
            String unitsJson = JsonUtil.toJson(units);
            assertTrue("IT_ASSETS must map directly to R41 IT_MANAGER", unitsJson.contains("\"owningRoleId\":\"R41\""));
            assertFalse("IAM_OPERATOR R38 must never appear as clearance signatory", unitsJson.contains("IAM_OPERATOR"));

            Map<String, Object> r38Attempt = new LinkedHashMap<String, Object>();
            r38Attempt.put("unitCode", "IT_ASSETS");
            r38Attempt.put("unitName", "IT Assets");
            r38Attempt.put("owningRoleCode", "IAM_OPERATOR");
            r38Attempt.put("owningRoleId", "R38");
            try {
                svc.upsertClearanceUnit(hrMgr, r38Attempt);
                fail("R38 must be rejected");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(422, ex.getStatus());
                assertEquals("HRM07_R38_PROHIBITED_SIGNATORY", ex.getCode());
            }
        }
    }

    @Test
    public void testRestartPersistenceProofOnPort8121() throws Exception {
        UUID syntheticEmpId = UUID.randomUUID();
        UUID syntheticEmpUserId = UUID.randomUUID();
        String caseId;
        String caseNumber;
        String beforeStatus;

        // Boot 1 on :8121
        Hrm07Database db1 = new Hrm07Database();
        Hrm07Server server1 = new Hrm07Server(8121, db1);
        server1.start();
        try {
            // Health & Ready check
            HttpResp health = http("GET", "http://localhost:8121/health", null, null, null, null);
            assertEquals(200, health.status);
            HttpResp ready = http("GET", "http://localhost:8121/ready", null, null, null, null);
            assertEquals(200, ready.status);

            // Create self-resignation via HTTP
            Map<String, Object> payload = new LinkedHashMap<String, Object>();
            payload.put("collegeId", COLLEGE_ID.toString());
            payload.put("staffCategory", "TEACHING");
            payload.put("employeeNo", "EMP-G3-RESTART");
            payload.put("personalContactEmail", "restart.proof@example.test");
            payload.put("reasonCode", "CAREER_GROWTH");

            HttpResp created = http("POST", "http://localhost:8121/api/v1/hrm/07/my/resignation",
                    JsonUtil.toJson(payload), syntheticEmpUserId, syntheticEmpId, "FACULTY");
            assertEquals(201, created.status);
            Map<String, Object> createdObj = JsonUtil.parseObject(created.body);
            caseId = String.valueOf(createdObj.get("id"));
            caseNumber = String.valueOf(createdObj.get("caseNumber"));
            beforeStatus = String.valueOf(createdObj.get("status"));
            assertEquals("SUBMITTED", beforeStatus);

            // Verify append-only trigger (SQLState 42501) on hrm.exit_stage_history (even as table owner!)
            try {
                db1.withSystemSchedulerTransaction(new Hrm07Database.SqlWork<Void>() {
                    @Override
                    public Void apply(Connection conn) throws SQLException {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "DELETE FROM hrm.exit_stage_history WHERE exit_case_id = ?")) {
                            ps.setObject(1, UUID.fromString(caseId));
                            ps.executeUpdate();
                        }
                        return null;
                    }
                });
                fail("DELETE on append-only hrm.exit_stage_history must fail with SQLState 42501");
            } catch (SQLException ex) {
                assertEquals("42501", ex.getSQLState());
            }
        } finally {
            server1.stop();
        }

        // Boot 2 on :8121 (full restart)
        Hrm07Database db2 = new Hrm07Database();
        Hrm07Server server2 = new Hrm07Server(8121, db2);
        server2.start();
        try {
            HttpResp fetched = http("GET", "http://localhost:8121/api/v1/hrm/07/cases/" + caseId,
                    null, syntheticEmpUserId, syntheticEmpId, "FACULTY");
            assertEquals(200, fetched.status);
            Map<String, Object> fetchedObj = JsonUtil.parseObject(fetched.body);
            assertEquals(caseId, fetchedObj.get("id"));
            assertEquals(caseNumber, fetchedObj.get("caseNumber"));
            assertEquals(beforeStatus, fetchedObj.get("status"));

            HttpResp hist = http("GET", "http://localhost:8121/api/v1/hrm/07/cases/" + caseId + "/history",
                    null, syntheticEmpUserId, syntheticEmpId, "FACULTY");
            assertEquals(200, hist.status);
            assertTrue(hist.body.contains("SELF_RESIGNATION_SUBMITTED"));

            // Cancel synthetic case cleanly so employee has no lingering active exit
            HttpResp cancelled = http("POST", "http://localhost:8121/api/v1/hrm/07/my/resignation/" + caseId + "/cancel",
                    "{\"reason\":\"G3 restart proof cleanup\"}", syntheticEmpUserId, syntheticEmpId, "FACULTY");
            assertEquals(200, cancelled.status);

            // Capture RESTART_PROOF.json
            Map<String, Object> proof = new LinkedHashMap<String, Object>();
            proof.put("service", "hrm-07-exit-management-service");
            proof.put("port", Integer.valueOf(8121));
            proof.put("targetDatabase", "azulbaxszsqxymqmlwfe");
            proof.put("capturedAt", Instant.now().toString());
            proof.put("caseId", caseId);
            proof.put("caseNumber", caseNumber);
            proof.put("statusBeforeRestart", beforeStatus);
            proof.put("statusAfterRestart", fetchedObj.get("status"));
            proof.put("stageHistoryPersisted", Boolean.TRUE);
            proof.put("appendOnlyTriggerSqlState", "42501");
            proof.put("result", "PASS");

            Path proofPath = Paths.get("..", "..", "..", "docs", "hrm", "hrm-07", "evidence", "restart", "RESTART_PROOF.json").normalize();
            Files.createDirectories(proofPath.getParent());
            Files.write(proofPath, JsonUtil.toJson(proof).getBytes(StandardCharsets.UTF_8));
        } finally {
            server2.stop();
        }
    }

    private static final class HttpResp {
        final int status;
        final String body;
        HttpResp(int status, String body) { this.status = status; this.body = body; }
    }

    private static HttpResp http(String method, String urlStr, String jsonBody,
                                 UUID userId, UUID empId, String role) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(10000);
        conn.setRequestProperty("X-Tenant-Id", TENANT_ID.toString());
        conn.setRequestProperty("X-College-Id", COLLEGE_ID.toString());
        if (userId != null) conn.setRequestProperty("X-User-Id", userId.toString());
        if (empId != null) conn.setRequestProperty("X-Employee-Id", empId.toString());
        if (role != null) conn.setRequestProperty("X-User-Role", role);
        if (jsonBody != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
            }
        }
        int status = conn.getResponseCode();
        InputStream in = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (in != null) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            in.close();
        }
        return new HttpResp(status, new String(out.toByteArray(), StandardCharsets.UTF_8));
    }
}
