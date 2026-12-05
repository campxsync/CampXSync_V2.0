package com.campx.cadm.reporting;

import com.campx.cadm.reporting.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.reporting.controller.Cadm06Controller;
import com.campx.cadm.reporting.fixture.SyntheticStubSource;
import com.campx.cadm.reporting.registry.ApprovedReportRegistry;
import com.campx.cadm.reporting.repository.InMemoryCadm06Repository;
import com.campx.cadm.reporting.scope.HodDepartmentScopeClient;
import com.campx.cadm.reporting.scope.StaticHodDepartmentScopeClient;
import com.campx.cadm.reporting.security.Cadm06RateLimiter;
import com.campx.cadm.reporting.security.GatewayHmacVerifier;
import com.campx.cadm.reporting.server.Cadm06Server;
import com.campx.cadm.reporting.service.Cadm06DomainService;
import com.campx.cadm.reporting.util.SimpleJsonParser;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class Cadm06S2RunHistoryAndPerfTest {

    private Cadm06Server server;
    private int port = 18114;
    private String prevAuth;
    private Cadm06RateLimiter rateLimiter;
    private final AtomicReference<List<UUID>> hodDepartments =
            new AtomicReference<List<UUID>>(Collections.<UUID>emptyList());

    @Before
    public void setUp() throws Exception {
        prevAuth = System.getProperty("campx.internal.auth.enabled");
        System.setProperty("campx.internal.auth.enabled", "false");
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        SyntheticStubSource.setTestProfileOverride(Boolean.TRUE);
        hodDepartments.set(Collections.<UUID>emptyList());

        rateLimiter = new Cadm06RateLimiter(60, 60_000L);
        HodDepartmentScopeClient mutableClient = new HodDepartmentScopeClient() {
            @Override
            public List<UUID> listDepartmentIds(UUID tenantId, UUID collegeId, UUID userId, String role) {
                List<UUID> ids = hodDepartments.get();
                return ids == null ? Collections.<UUID>emptyList() : ids;
            }
        };
        Cadm06DomainService svc = new Cadm06DomainService(null, new ApprovedReportRegistry(),
                new InMemoryCadm06Repository(), mutableClient);
        svc.setDbPermissionCheckEnabled(false);
        Cadm06Controller ctrl = new Cadm06Controller(svc, new GatewayHmacVerifier(), rateLimiter);
        server = new Cadm06Server(ctrl, 0);
        port = server.getPort();
        server.start();
    }

    @After
    public void tearDown() {
        if (server != null) server.stop();
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        SyntheticStubSource.clearTestProfileOverride();
        if (prevAuth == null) System.clearProperty("campx.internal.auth.enabled");
        else System.setProperty("campx.internal.auth.enabled", prevAuth);
    }

    @Test
    public void synchronousRunPagingStatesAndHistoryVisibility() throws Exception {
        String r04 = UUID.randomUUID().toString();
        String r05 = UUID.randomUUID().toString();
        String r08 = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();
        UUID dept = UUID.randomUUID();
        UUID otherDept = UUID.randomUUID();

        // 1. Default page size 25, hard cap 100
        HttpResp okDefault = post("/api/v1/cadm/06/synthetic/run",
                "{\"scenario\":\"SUCCESS\",\"maxRows\":30}", r04, t, c, "R04");
        assertEquals(200, okDefault.status);
        Map<String, Object> m = SimpleJsonParser.parseObject(okDefault.body);
        assertEquals("COMPLETED", m.get("runState"));
        assertEquals("SYNTH_ACTIVE", m.get("sourceStatus"));
        assertEquals(Boolean.FALSE, m.get("resultsPersisted"));
        assertEquals(Integer.valueOf(25), Integer.valueOf(((Number) m.get("pageSize")).intValue()));
        assertEquals(25, ((List<?>) m.get("rows")).size());

        HttpResp okCap = post("/api/v1/cadm/06/synthetic/run?page=1&pageSize=200",
                "{\"scenario\":\"SUCCESS\",\"maxRows\":30}", r04, t, c, "R04");
        assertEquals(200, okCap.status);
        Map<String, Object> mCap = SimpleJsonParser.parseObject(okCap.body);
        assertEquals(Integer.valueOf(100), Integer.valueOf(((Number) mCap.get("pageSize")).intValue()));

        // 2. No data, source unavailable, timeout, oversized, partial
        HttpResp noData = post("/api/v1/cadm/06/synthetic/run", "{\"scenario\":\"NO_DATA\"}", r05, t, c, "R05");
        assertTrue(noData.body.contains("No report data available for the selected scope and period."));
        assertTrue(noData.body.contains("COMPLETED"));

        HttpResp unavail = post("/api/v1/cadm/06/synthetic/run", "{\"scenario\":\"SOURCE_UNAVAILABLE\"}", r05, t, c, "R05");
        assertTrue(unavail.body.contains("FAILED"));

        HttpResp timeout = post("/api/v1/cadm/06/synthetic/run", "{\"scenario\":\"TIMEOUT\"}", r05, t, c, "R05");
        assertTrue(timeout.body.contains("TIMED_OUT"));

        HttpResp partial = post("/api/v1/cadm/06/synthetic/run", "{\"scenario\":\"PARTIAL\"}", r05, t, c, "R05");
        assertTrue(partial.body.contains("PARTIAL_SOURCE_DATA"));

        // 3. HOD department scope from ACD-01 double (not client header): positive + mismatch deny
        hodDepartments.set(Collections.singletonList(dept));
        HttpResp hodOk = post("/api/v1/cadm/06/synthetic/run", "{\"scenario\":\"SUCCESS\"}", r08, t, c, "R08");
        assertEquals(200, hodOk.status);
        assertTrue(hodOk.body.contains("DEPARTMENT"));
        assertTrue(hodOk.body.contains("hod-department-scope") || hodOk.body.contains("ACD-01"));

        HttpResp hodMismatch = post("/api/v1/cadm/06/synthetic/run?departmentId=" + otherDept,
                "{\"scenario\":\"SUCCESS\"}", r08, t, c, "R08");
        assertEquals(403, hodMismatch.status);
        assertTrue(hodMismatch.body.contains("CADM06_DEPARTMENT_SCOPE_DENIED"));

        // Empty ACD-01 response fail-closes
        hodDepartments.set(Collections.<UUID>emptyList());
        HttpResp hodEmpty = post("/api/v1/cadm/06/synthetic/run", "{\"scenario\":\"SUCCESS\"}", r08, t, c, "R08");
        assertEquals(403, hodEmpty.status);
        assertTrue(hodEmpty.body.contains("CADM06_DEPARTMENT_SCOPE_UNAVAILABLE"));
        hodDepartments.set(Collections.singletonList(dept));

        // 4. History visibility: R04 sees all runs so far, R05 sees only its runs
        HttpResp histR04 = get("/api/v1/cadm/06/history", r04, t, c, "R04");
        assertEquals(200, histR04.status);
        assertEquals(7, ((List<?>) SimpleJsonParser.parseObject(histR04.body).get("items")).size());

        HttpResp histR05 = get("/api/v1/cadm/06/history", r05, t, c, "R05");
        assertEquals(200, histR05.status);
        assertEquals(4, ((List<?>) SimpleJsonParser.parseObject(histR05.body).get("items")).size());
    }

    @Test
    public void serviceRateLimitAndMeasuredP95For25Results() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        List<Long> latencies = new ArrayList<Long>();
        for (int i = 0; i < 20; i++) {
            long s = System.nanoTime();
            HttpResp r = post("/api/v1/cadm/06/synthetic/run?pageSize=25", "{\"scenario\":\"SUCCESS\"}", u, t, c, "R04");
            assertEquals(200, r.status);
            latencies.add(Long.valueOf((System.nanoTime() - s) / 1_000_000L));
        }
        Collections.sort(latencies);
        long p95 = latencies.get((int) Math.ceil(0.95 * latencies.size()) - 1).longValue();
        System.out.println("CADM-06 Synthetic 25-row Run unit p95=" + p95 + "ms");
        assertTrue("Expected p95 <= 2000ms, got " + p95, p95 <= 2000L);

        boolean hit429 = false;
        for (int i = 0; i < 50; i++) {
            HttpResp r = post("/api/v1/cadm/06/synthetic/run?pageSize=25", "{\"scenario\":\"SUCCESS\"}", u, t, c, "R04");
            if (r.status == 429) {
                hit429 = true;
                assertTrue(r.body.contains("CADM06_RATE_LIMITED"));
                break;
            }
        }
        assertTrue("Expected HTTP 429 rate limit under burst", hit429);
    }

    private static final class HttpResp {
        final int status;
        final String body;
        HttpResp(int status, String body) { this.status = status; this.body = body; }
    }

    private HttpResp get(String path, String u, String t, String c, String role) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + port + path).openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("X-User-Id", u);
        conn.setRequestProperty("X-Tenant-Id", t);
        conn.setRequestProperty("X-College-Id", c);
        conn.setRequestProperty("X-User-Role", role);
        return readResp(conn);
    }

    private HttpResp post(String path, String json, String u, String t, String c, String role) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + port + path).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("X-User-Id", u);
        conn.setRequestProperty("X-Tenant-Id", t);
        conn.setRequestProperty("X-College-Id", c);
        conn.setRequestProperty("X-User-Role", role);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(json.getBytes("UTF-8"));
        }
        return readResp(conn);
    }

    private static HttpResp readResp(HttpURLConnection conn) throws Exception {
        int status = conn.getResponseCode();
        InputStream is = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (is != null) {
            byte[] buf = new byte[1024];
            int n;
            while ((n = is.read(buf)) >= 0) out.write(buf, 0, n);
        }
        return new HttpResp(status, new String(out.toByteArray(), "UTF-8"));
    }
}
