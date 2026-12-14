package com.campx.hrm.analytics;

import com.campx.hrm.analytics.persistence.Hrm08Database;
import com.campx.hrm.analytics.security.Hrm08SecurityContext;
import com.campx.hrm.analytics.server.Hrm08Server;
import com.campx.hrm.analytics.service.Hrm08DomainService;
import com.campx.hrm.analytics.util.JsonUtil;
import com.campx.hrm.analytics.util.ProblemJson;
import org.junit.Assume;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Live DEV Supabase Gate G3 integration & restart-durability test (US-001..US-010, US-015..US-016,
 * US-045, US-048) targeting DEV azulbaxszsqxymqmlwfe ONLY.
 * Captures docs/hrm/hrm-08/RESTART_PROOF.json across a real :8122 stop/start cycle.
 */
public class Hrm08GateG3LiveIntegrationTest {

    private static final UUID DEV_TENANT_ID = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID HR_MANAGER_USER = UUID.fromString("22222222-2222-4222-8222-000000000117");
    private static final UUID PRINCIPAL_INST_USER = UUID.fromString("22222222-2222-4222-8222-000000000105");
    private static final UUID PRINCIPAL_COLLEGE_USER = UUID.fromString("22222222-2222-4222-8222-000000000205");
    private static final UUID COLLEGE_A = UUID.fromString("c0000000-0000-0000-0000-000000000001");

    @Test
    public void liveDevG3FoundationGovernanceAndRestartProof() throws Exception {
        String dbUrl = System.getenv("SUPABASE_JDBC_URL");
        String dbUser = System.getenv("SUPABASE_USER");
        Assume.assumeTrue("Skipping live DEV test: DEV azulbaxszsqxymqmlwfe not configured",
                dbUrl != null && ((dbUrl + " " + (dbUser == null ? "" : dbUser)).contains("azulbaxszsqxymqmlwfe")));

        System.setProperty("CAMPX_INTERNAL_AUTH_ENABLED", "false");
        String suffix = String.valueOf(System.currentTimeMillis() % 100000L);
        String testKpiCode = "G3_TEST_KPI_" + suffix;
        String testPurposeCode = "G3_PURPOSE_" + suffix;

        Hrm08Database db1 = new Hrm08Database();
        Hrm08Server server1 = new Hrm08Server(8122, db1);
        server1.start();
        try {
            // 1. US-001: /health & /ready on :8122
            HttpResp health = http("GET", "http://localhost:8122/health", null, null);
            assertEquals(200, health.status);
            assertTrue(health.body.contains("\"UP\""));

            HttpResp ready = http("GET", "http://localhost:8122/ready", null, null);
            assertEquals(200, ready.status);
            assertTrue(ready.body.contains("\"READY\""));

            Hrm08DomainService svc = server1.getService();
            Hrm08SecurityContext r17 = new Hrm08SecurityContext(DEV_TENANT_ID, HR_MANAGER_USER, null, null, null, "HR_MANAGER", "", "g3-r17");
            Hrm08SecurityContext r05Inst = new Hrm08SecurityContext(DEV_TENANT_ID, PRINCIPAL_INST_USER, null, null, null, "PRINCIPAL", "", "g3-r05-inst");
            Hrm08SecurityContext r05Single = new Hrm08SecurityContext(DEV_TENANT_ID, PRINCIPAL_COLLEGE_USER, null, COLLEGE_A, null, "PRINCIPAL", "", "g3-r05-col");

            // 2. US-007: Verify all 14 canonical Appendix A KPIs are seeded
            Map<String, Object> kpiList = svc.listKpis(r17, null, true);
            assertTrue(((Number) kpiList.get("total")).intValue() >= 14);

            // Create versioned KPI v1 & v2
            Map<String, Object> kpiReq = new LinkedHashMap<String, Object>();
            kpiReq.put("kpiCode", testKpiCode);
            kpiReq.put("name", "Gate G3 Durability KPI");
            kpiReq.put("domainSource", "HRM-01");
            kpiReq.put("sensitivityTier", "A1");
            kpiReq.put("formulaExpression", "COUNT(active_employees)");
            kpiReq.put("unit", "COUNT");
            kpiReq.put("periodCalendar", "AY");
            Map<String, Object> v1 = svc.createKpiVersion(r17, kpiReq);
            assertEquals(Integer.valueOf(1), v1.get("formulaVersion"));
            kpiReq.put("formulaExpression", "COUNT(active_employees) * 1.0");
            Map<String, Object> v2 = svc.createKpiVersion(r17, kpiReq);
            assertEquals(Integer.valueOf(2), v2.get("formulaVersion"));

            // 3. US-008 + US-048: Policy hard floor + directional dual-approval + single-college R05 denial
            try {
                Map<String, Object> badK = new LinkedHashMap<String, Object>();
                badK.put("kAnonymityMinCohort", Integer.valueOf(4));
                svc.updatePolicy(r17, badK);
                fail("Expected 422 HRM08_K_FLOOR_VIOLATION");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(422, ex.getStatus());
                assertEquals("HRM08_K_FLOOR_VIOLATION", ex.getCode());
            }

            // Tighten k: 5 -> 10 applies directly
            Map<String, Object> tighten = new LinkedHashMap<String, Object>();
            tighten.put("kAnonymityMinCohort", Integer.valueOf(10));
            Map<String, Object> tightened = svc.updatePolicy(r17, tighten);
            assertEquals("APPLIED", tightened.get("status"));

            // Relax k: 10 -> 5 queues pending_governance_change
            Map<String, Object> relax = new LinkedHashMap<String, Object>();
            relax.put("kAnonymityMinCohort", Integer.valueOf(5));
            relax.put("reason", "Restore default k=5");
            Map<String, Object> queued = svc.updatePolicy(r17, relax);
            assertEquals("PENDING_DUAL_APPROVAL", queued.get("status"));

            // Single-college R05 denied 403 on tenant-wide governance change (HRM08-OD-14)
            try {
                svc.approvePendingPolicyChange(r05Single, Collections.<String, Object>singletonMap("approve", Boolean.TRUE));
                fail("Expected 403 HRM08_INSTITUTION_SCOPE_REQUIRED");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
                assertEquals("HRM08_INSTITUTION_SCOPE_REQUIRED", ex.getCode());
            }

            // Self-approval by requester R17 denied 403 SOD_VIOLATION
            try {
                svc.approvePendingPolicyChange(r17, Collections.<String, Object>singletonMap("approve", Boolean.TRUE));
                fail("Expected 403 SOD_VIOLATION");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(403, ex.getStatus());
                assertEquals("SOD_VIOLATION", ex.getCode());
            }

            // Institution-level R05 approves -> k restored to 5
            Map<String, Object> approved = svc.approvePendingPolicyChange(r05Inst,
                    Collections.<String, Object>singletonMap("approve", Boolean.TRUE));
            assertEquals("APPROVED", approved.get("status"));

            // 4. US-048: Purpose code creation
            Map<String, Object> purposeReq = new LinkedHashMap<String, Object>();
            purposeReq.put("code", testPurposeCode);
            purposeReq.put("label", "Gate G3 Restart Proof Purpose");
            purposeReq.put("category", "STATUTORY_FILING");
            Map<String, Object> createdPurpose = svc.createPurposeCode(r17, purposeReq);
            assertEquals(testPurposeCode, createdPurpose.get("code"));

            // 5. US-010: Snapshot ingestion rejects raw PAN & proves service-only FORCE RLS on workforce_snapshots
            Map<String, Object> badSnap = new LinkedHashMap<String, Object>();
            Map<String, Object> badRec = new LinkedHashMap<String, Object>();
            badRec.put("employeeId", UUID.randomUUID().toString());
            badRec.put("pan", "ABCDE1234F");
            badSnap.put("records", Collections.singletonList(badRec));
            try {
                svc.ingestSnapshotBatch(r17, badSnap);
                fail("Expected 422 HRM08_FORBIDDEN_PII_FIELD");
            } catch (ProblemJson.ApiException ex) {
                assertEquals(422, ex.getStatus());
                assertEquals("HRM08_FORBIDDEN_PII_FIELD", ex.getCode());
            }

            // Direct interactive SELECT on hrm.analytics_workforce_snapshots as HR_MANAGER returns 0 rows
            Integer directWsCount = db1.withTenantTransaction(r17, new Hrm08Database.SqlWork<Integer>() {
                @Override
                public Integer apply(Connection conn) throws java.sql.SQLException {
                    try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*)::int FROM hrm.analytics_workforce_snapshots");
                         ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? Integer.valueOf(rs.getInt(1)) : Integer.valueOf(-1);
                    }
                }
            });
            assertEquals(Integer.valueOf(0), directWsCount);

            // 6. Scheduler advisory-lock sweep (US-001)
            server1.getScheduler().runSweepOnce();
            assertTrue(server1.getScheduler().getSweepCount() >= 1);
        } finally {
            server1.stop();
        }

        // 7. US-003: Restart Durability Proof — boot brand-new Hrm08Server on :8122 and verify persisted rows
        Hrm08Database db2 = new Hrm08Database();
        Hrm08Server server2 = new Hrm08Server(8122, db2);
        server2.start();
        try {
            HttpResp readyAfter = http("GET", "http://localhost:8122/ready", null, null);
            assertEquals(200, readyAfter.status);

            Hrm08SecurityContext r17 = new Hrm08SecurityContext(DEV_TENANT_ID, HR_MANAGER_USER, null, null, null, "HR_MANAGER", "", "g3-restart");
            Map<String, Object> kpisAfter = server2.getService().listKpis(r17, null, true);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> kpiItems = (List<Map<String, Object>>) kpisAfter.get("items");
            boolean foundV2 = false;
            for (Map<String, Object> item : kpiItems) {
                if (testKpiCode.equals(item.get("kpiCode")) && Integer.valueOf(2).equals(item.get("formulaVersion"))) {
                    foundV2 = true;
                    break;
                }
            }
            assertTrue("Expected KPI v2 to survive :8122 restart", foundV2);

            Map<String, Object> purposesAfter = server2.getService().listPurposeCodes(r17);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> pItems = (List<Map<String, Object>>) purposesAfter.get("items");
            boolean foundPurpose = false;
            for (Map<String, Object> item : pItems) {
                if (testPurposeCode.equals(item.get("code"))) {
                    foundPurpose = true;
                    break;
                }
            }
            assertTrue("Expected purpose code to survive :8122 restart", foundPurpose);

            // Write RESTART_PROOF.json
            Map<String, Object> proof = new LinkedHashMap<String, Object>();
            proof.put("service", "hrm-08-hr-analytics-service");
            proof.put("port", Integer.valueOf(8122));
            proof.put("targetDevRef", "azulbaxszsqxymqmlwfe");
            proof.put("capturedAt", Instant.now().toString());
            proof.put("persistedKpiCode", testKpiCode);
            proof.put("persistedKpiVersion", Integer.valueOf(2));
            proof.put("persistedPurposeCode", testPurposeCode);
            proof.put("survivedRestart", Boolean.TRUE);
            proof.put("readyAfterRestartHttpStatus", Integer.valueOf(readyAfter.status));

            File proofFile = new File("../../../docs/hrm/hrm-08/RESTART_PROOF.json");
            if (!proofFile.getParentFile().exists()) {
                proofFile = new File("docs/hrm/hrm-08/RESTART_PROOF.json");
            }
            proofFile.getParentFile().mkdirs();
            try (OutputStream os = new FileOutputStream(proofFile)) {
                os.write(JsonUtil.toJson(proof).getBytes(StandardCharsets.UTF_8));
            }

            // Cleanup synthetic test KPI & purpose code so DEV remains spotless
            db2.withTenantTransaction(r17, new Hrm08Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws java.sql.SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "DELETE FROM hrm.analytics_kpi_definitions WHERE tenant_id = ? AND kpi_code = ?")) {
                        ps.setObject(1, DEV_TENANT_ID);
                        ps.setString(2, testKpiCode);
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = conn.prepareStatement(
                            "DELETE FROM hrm.analytics_purpose_codes WHERE tenant_id = ? AND code = ?")) {
                        ps.setObject(1, DEV_TENANT_ID);
                        ps.setString(2, testPurposeCode);
                        ps.executeUpdate();
                    }
                    return null;
                }
            });
        } finally {
            server2.stop();
        }
    }

    private static final class ExceptionSql extends java.sql.SQLException {}

    private static final class HttpResp {
        final int status;
        final String body;
        HttpResp(int status, String body) { this.status = status; this.body = body; }
    }

    private static HttpResp http(String method, String urlStr, Map<String, String> headers, String body) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(10000);
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                conn.setRequestProperty(e.getKey(), e.getValue());
            }
        }
        if (body != null) {
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int status = conn.getResponseCode();
        InputStream is = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        if (is != null) {
            byte[] buf = new byte[1024];
            int n;
            while ((n = is.read(buf)) >= 0) baos.write(buf, 0, n);
        }
        return new HttpResp(status, new String(baos.toByteArray(), StandardCharsets.UTF_8));
    }
}
