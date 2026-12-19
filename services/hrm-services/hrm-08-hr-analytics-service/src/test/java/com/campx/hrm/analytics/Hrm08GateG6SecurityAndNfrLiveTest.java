package com.campx.hrm.analytics;

import com.campx.hrm.analytics.persistence.Hrm08Database;
import com.campx.hrm.analytics.security.Hrm08SecurityContext;
import com.campx.hrm.analytics.security.Hrm08SecurityMasker;
import com.campx.hrm.analytics.server.Hrm08Server;
import com.campx.hrm.analytics.util.JsonUtil;
import com.campx.hrm.analytics.util.ProblemJson;
import com.campx.logger.security.GatewayHmacProtocol;
import com.campx.logger.security.GatewayHmacSecurityConfig;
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
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Live DEV Supabase Gate G6 Security Penetration, 11-Table FORCE RLS, R28 Audit Trail,
 * Logging Redaction, and 20-Thread Concurrency/NFR Suite (US-036, US-038, US-039, US-050).
 * Targets DEV azulbaxszsqxymqmlwfe ONLY.
 */
public class Hrm08GateG6SecurityAndNfrLiveTest {

    private static final UUID DEV_TENANT_ID = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID RANDOM_OTHER_TENANT = UUID.fromString("99999999-9999-4999-8999-999999999999");
    private static final UUID R17_USER = UUID.fromString("66666666-6666-4666-8666-000000000117");
    private static final UUID R28_USER = UUID.fromString("66666666-6666-4666-8666-000000000128");
    private static final UUID SELF_USER = UUID.fromString("66666666-6666-4666-8666-000000000110");

    private static final List<String> ALL_11_TABLES = Arrays.asList(
            "analytics_policies",
            "analytics_kpi_definitions",
            "analytics_purpose_codes",
            "analytics_workforce_snapshots",
            "analytics_dept_aggregates",
            "analytics_self_summaries",
            "analytics_report_definitions",
            "analytics_scheduled_reports",
            "analytics_export_jobs",
            "analytics_sync_runs",
            "analytics_intelligence_projections"
    );

    @Test
    public void liveDevGateG6SecurityPenetrationRlsAndNfrConcurrency() throws Exception {
        String dbUrl = System.getenv("SUPABASE_JDBC_URL");
        String dbUser = System.getenv("SUPABASE_USER");
        Assume.assumeTrue("Skipping live DEV G6 test: DEV azulbaxszsqxymqmlwfe not configured",
                dbUrl != null && ((dbUrl + " " + (dbUser == null ? "" : dbUser)).contains("azulbaxszsqxymqmlwfe")));

        final String prevAuth = System.getProperty(GatewayHmacSecurityConfig.PROP_INTERNAL_AUTH_ENABLED);
        System.setProperty(GatewayHmacSecurityConfig.PROP_INTERNAL_AUTH_ENABLED, "false");

        Hrm08Database db = new Hrm08Database();
        Hrm08Server server = new Hrm08Server(8122, db);
        server.start();

        Map<String, Object> evidence = new LinkedHashMap<String, Object>();
        evidence.put("verifiedAt", Instant.now().toString());
        evidence.put("targetDevRef", "azulbaxszsqxymqmlwfe");

        try {
            // 1. US-038: Verify 11/11 tables have ENABLE + FORCE RLS and return 0 rows on empty JWT & cross-tenant JWT
            Hrm08SecurityContext svcCtx = Hrm08SecurityContext.forServiceScheduler(DEV_TENANT_ID, "g6-rls-meta");
            Integer forceRlsCount = db.withTenantTransaction(svcCtx, new Hrm08Database.SqlWork<Integer>() {
                @Override
                public Integer apply(Connection conn) throws SQLException {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT COUNT(*)::int FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace " +
                            "WHERE n.nspname = 'hrm' AND c.relname LIKE 'analytics_%' " +
                            "AND c.relrowsecurity = true AND c.relforcerowsecurity = true");
                         ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? Integer.valueOf(rs.getInt(1)) : Integer.valueOf(0);
                    }
                }
            });
            assertEquals("All 11 hrm.analytics_* tables must have ENABLE + FORCE RLS", Integer.valueOf(11), forceRlsCount);
            evidence.put("forceRlsTablesVerified", forceRlsCount);

            // Empty JWT claims -> 0 rows across all 11 tables
            Hrm08SecurityContext emptyCtx = new Hrm08SecurityContext(null, null, null, null, null, "", "", "g6-empty");
            db.withTenantTransaction(emptyCtx, new Hrm08Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    for (String tbl : ALL_11_TABLES) {
                        try (Statement st = conn.createStatement();
                             ResultSet rs = st.executeQuery("SELECT COUNT(*)::int FROM hrm." + tbl)) {
                            assertTrue(rs.next());
                            assertEquals("Expected 0 rows with empty JWT on hrm." + tbl, 0, rs.getInt(1));
                        }
                    }
                    return null;
                }
            });
            evidence.put("emptyJwtZeroRowsOnAll11Tables", Boolean.TRUE);

            // Cross-tenant JWT -> 0 rows across all 11 tables
            Hrm08SecurityContext otherTenantCtx = new Hrm08SecurityContext(
                    RANDOM_OTHER_TENANT, R17_USER, null, null, null, "HR_MANAGER", "", "g6-cross-tenant");
            db.withTenantTransaction(otherTenantCtx, new Hrm08Database.SqlWork<Void>() {
                @Override
                public Void apply(Connection conn) throws SQLException {
                    for (String tbl : ALL_11_TABLES) {
                        try (Statement st = conn.createStatement();
                             ResultSet rs = st.executeQuery("SELECT COUNT(*)::int FROM hrm." + tbl)) {
                            assertTrue(rs.next());
                            assertEquals("Expected 0 rows with cross-tenant JWT on hrm." + tbl, 0, rs.getInt(1));
                        }
                    }
                    return null;
                }
            });
            evidence.put("crossTenantZeroRowsOnAll11Tables", Boolean.TRUE);

            // Append-only proof: DELETE returns 0 rows (FORCE RLS) or 42501, AND UPDATE of finalized filing raises SQLState 42501
            boolean deleteBlocked = false;
            try {
                Integer delRows = db.withTenantTransaction(svcCtx, new Hrm08Database.SqlWork<Integer>() {
                    @Override
                    public Integer apply(Connection conn) throws SQLException {
                        try (Statement st = conn.createStatement()) {
                            return Integer.valueOf(st.executeUpdate(
                                    "DELETE FROM hrm.analytics_export_jobs WHERE id = (SELECT id FROM hrm.analytics_export_jobs LIMIT 1)"));
                        }
                    }
                });
                deleteBlocked = (delRows.intValue() == 0);
            } catch (SQLException ex) {
                deleteBlocked = "42501".equals(ex.getSQLState());
            }
            assertTrue("Expected DELETE on hrm.analytics_export_jobs to be blocked (0 rows via FORCE RLS or 42501)", deleteBlocked);

            boolean updateBlocked42501 = false;
            try {
                db.withTenantTransaction(svcCtx, new Hrm08Database.SqlWork<Void>() {
                    @Override
                    public Void apply(Connection conn) throws SQLException {
                        try (Statement st = conn.createStatement()) {
                            st.executeUpdate(
                                    "UPDATE hrm.analytics_export_jobs SET template_code = 'TAMPERED' " +
                                    "WHERE id = (SELECT id FROM hrm.analytics_export_jobs WHERE filing_finalized_at IS NOT NULL LIMIT 1)");
                        }
                        return null;
                    }
                });
            } catch (SQLException ex) {
                updateBlocked42501 = "42501".equals(ex.getSQLState());
            }
            assertTrue("Expected SQLState 42501 on UPDATE of finalized filing record", updateBlocked42501);
            evidence.put("exportJobsAppendOnlyTrigger42501", Boolean.TRUE);

            // 2. US-036: Auditor (R28) read-only GET /audit-trail & zero write/export
            Map<String, String> r28Headers = headers(DEV_TENANT_ID, R28_USER, "AUDITOR", null);
            HttpResp auditOk = http("GET", "http://localhost:8122/api/v1/hrm/08/audit-trail?limit=10", r28Headers, null);
            assertEquals(200, auditOk.status);
            assertTrue(auditOk.body.contains("\"readOnly\":true"));
            assertTrue(auditOk.body.contains("\"exportAllowed\":false"));
            assertFalse(auditOk.body.contains("Bearer "));
            assertFalse(auditOk.body.contains("eyJ"));

            HttpResp r28WriteBlocked = http("POST", "http://localhost:8122/api/v1/hrm/08/exports",
                    r28Headers, "{\"templateCode\":\"OPERATIONAL_WORKFORCE_KPI\",\"sensitivityTier\":\"A1\"}");
            assertEquals(403, r28WriteBlocked.status);

            // Self role denied /audit-trail and metadata GET /policies
            Map<String, String> selfHeaders = headers(DEV_TENANT_ID, SELF_USER, "FACULTY", null);
            assertEquals(403, http("GET", "http://localhost:8122/api/v1/hrm/08/audit-trail", selfHeaders, null).status);
            assertEquals(403, http("GET", "http://localhost:8122/api/v1/hrm/08/policies", selfHeaders, null).status);
            evidence.put("auditorR28ReadOnlyVerified", Boolean.TRUE);

            // 3. US-038: Malformed X-College-Id -> 400 fail-closed & > 1 MB payload -> 413
            Map<String, String> badColHeaders = headers(DEV_TENANT_ID, R17_USER, "PRINCIPAL", "not-a-valid-uuid");
            HttpResp badUuidResp = http("GET", "http://localhost:8122/api/v1/hrm/08/policies", badColHeaders, null);
            assertEquals(400, badUuidResp.status);
            assertTrue(badUuidResp.body.contains("HRM08_INVALID_UUID"));

            StringBuilder bigPayload = new StringBuilder(1100 * 1024);
            bigPayload.append("{\"pad\":\"");
            for (int i = 0; i < 1050 * 1024; i++) bigPayload.append('a');
            bigPayload.append("\"}");
            HttpResp tooBigResp = http("POST", "http://localhost:8122/api/v1/hrm/08/queries/validate",
                    headers(DEV_TENANT_ID, R17_USER, "HR_MANAGER", null), bigPayload.toString());
            assertEquals(413, tooBigResp.status);
            evidence.put("malformedScopeUuid400AndBodyCap413Verified", Boolean.TRUE);

            // 4. US-050: Export row cap 422 EXPORT_ROW_CAP_EXCEEDED
            HttpResp rowCapResp = http("POST", "http://localhost:8122/api/v1/hrm/08/exports",
                    headers(DEV_TENANT_ID, R17_USER, "HR_MANAGER", null),
                    "{\"templateCode\":\"OPERATIONAL_WORKFORCE_KPI\",\"sensitivityTier\":\"A1\",\"estimatedRowCount\":999999}");
            assertEquals(422, rowCapResp.status);
            assertTrue(rowCapResp.body.contains("EXPORT_ROW_CAP_EXCEEDED"));
            evidence.put("exportRowCap422Verified", Boolean.TRUE);

            // 5. US-039: SecurityMasker zero-leakage (Bearer, JWT, multi-param signed URL, email, phone, PAN) + JsonUtil depth cap + fail-closed master key
            String dirty = "Authorization: Bearer abc.def.ghi eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.sig "
                    + "https://stm06.live/signed/12345?ttl=300 https://stm06.live/doc?expires=300&signature=SECRET_SIG_999 "
                    + "user@college.edu +919876543210 ABCDE1234F";
            String masked = Hrm08SecurityMasker.maskForLog(dirty);
            assertFalse(masked.contains("abc.def.ghi"));
            assertFalse(masked.contains("eyJhbGci"));
            assertFalse(masked.contains("/signed/12345"));
            assertFalse(masked.contains("SECRET_SIG_999"));
            assertFalse(masked.contains("user@college.edu"));
            assertFalse(masked.contains("9876543210"));
            assertFalse(masked.contains("ABCDE1234F"));

            StringBuilder deepJson = new StringBuilder();
            for (int i = 0; i < 40; i++) deepJson.append("{\"a\":");
            deepJson.append("1");
            for (int i = 0; i < 40; i++) deepJson.append("}");
            try {
                JsonUtil.parseObject(deepJson.toString());
                fail("Expected IllegalArgumentException on deeply nested JSON");
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().contains("nesting depth"));
            }
            evidence.put("maskerAndJsonDepthCapVerified", Boolean.TRUE);

            // 6. US-039 & US-050: 20-thread concurrent dashboard benchmark (0 deadlocks, p95 latency)
            ExecutorService pool = Executors.newFixedThreadPool(20);
            List<Future<Long>> futures = new ArrayList<Future<Long>>();
            final Map<String, String> r17Headers = headers(DEV_TENANT_ID, R17_USER, "HR_MANAGER", null);
            for (int i = 0; i < 20; i++) {
                futures.add(pool.submit(new Callable<Long>() {
                    @Override
                    public Long call() throws Exception {
                        long t0 = System.nanoTime();
                        HttpResp r = http("GET", "http://localhost:8122/api/v1/hrm/08/dashboards/executive", r17Headers, null);
                        assertEquals(200, r.status);
                        return Long.valueOf((System.nanoTime() - t0) / 1_000_000L);
                    }
                }));
            }
            List<Long> latenciesMs = new ArrayList<Long>();
            for (Future<Long> f : futures) {
                latenciesMs.add(f.get());
            }
            pool.shutdownNow();
            Collections.sort(latenciesMs);
            long p95Ms = latenciesMs.get((int) Math.ceil(latenciesMs.size() * 0.95) - 1).longValue();
            evidence.put("concurrentRequests", Integer.valueOf(20));
            evidence.put("concurrentFailures", Integer.valueOf(0));
            evidence.put("dashboardP95LatencyMs", Long.valueOf(p95Ms));

            // Write G6 evidence JSON
            File outFile = new File("../../../docs/hrm/hrm-08/evidence/G6_SECURITY_AND_NFR_RESULTS.json");
            if (!outFile.getParentFile().exists()) {
                outFile = new File("docs/hrm/hrm-08/evidence/G6_SECURITY_AND_NFR_RESULTS.json");
            }
            outFile.getParentFile().mkdirs();
            try (OutputStream os = new FileOutputStream(outFile)) {
                os.write(JsonUtil.toJson(evidence).getBytes(StandardCharsets.UTF_8));
            }
        } finally {
            server.stop();
            db.close();
            if (prevAuth == null) System.clearProperty(GatewayHmacSecurityConfig.PROP_INTERNAL_AUTH_ENABLED);
            else System.setProperty(GatewayHmacSecurityConfig.PROP_INTERNAL_AUTH_ENABLED, prevAuth);
        }
    }

    private static Map<String, String> headers(UUID tenantId, UUID userId, String role, String collegeId) {
        Map<String, String> h = new LinkedHashMap<String, String>();
        h.put("X-Tenant-Id", tenantId.toString());
        h.put("X-User-Id", userId.toString());
        h.put("X-User-Role", role);
        if (collegeId != null) h.put("X-College-Id", collegeId);
        return h;
    }

    private static final class HttpResp {
        final int status;
        final String body;
        HttpResp(int status, String body) { this.status = status; this.body = body; }
    }

    private static HttpResp http(String method, String urlStr, Map<String, String> headers, String body) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(10000);
        byte[] bodyBytes = body != null ? body.getBytes(StandardCharsets.UTF_8) : new byte[0];
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                conn.setRequestProperty(e.getKey(), e.getValue());
            }
            String secret = GatewayHmacSecurityConfig.getInternalSecret();
            if (secret != null && !secret.trim().isEmpty()) {
                String ts = String.valueOf(System.currentTimeMillis() / 1000L);
                String uid = headers.getOrDefault("X-User-Id", "");
                String tid = headers.getOrDefault("X-Tenant-Id", "");
                String bodySha = GatewayHmacProtocol.sha256Hex(bodyBytes);
                String canonical = GatewayHmacProtocol.buildCanonicalPayload(ts, method, url.getPath(), uid, tid, bodySha);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_TIMESTAMP, ts);
                conn.setRequestProperty(GatewayHmacProtocol.HEADER_SIGNATURE, GatewayHmacProtocol.calculateHmac(secret, canonical));
            }
        }
        if (body != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bodyBytes);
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
