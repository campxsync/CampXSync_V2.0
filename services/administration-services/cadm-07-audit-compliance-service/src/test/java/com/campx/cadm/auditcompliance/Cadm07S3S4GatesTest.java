package com.campx.cadm.auditcompliance;

import com.campx.cadm.auditcompliance.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.auditcompliance.controller.Cadm07Controller;
import com.campx.cadm.auditcompliance.fixture.SyntheticFixtureSource;
import com.campx.cadm.auditcompliance.security.Cadm07RateLimiter;
import com.campx.cadm.auditcompliance.security.Cadm07SafeErrors;
import com.campx.cadm.auditcompliance.security.GatewayHmacVerifier;
import com.campx.cadm.auditcompliance.server.Cadm07Server;
import com.campx.cadm.auditcompliance.service.Cadm07DomainService;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm07S3S4GatesTest {

    private Cadm07Server server;
    private int port;
    private String prevAuth;
    private Cadm07RateLimiter rateLimiter;

    @Before
    public void setUp() throws Exception {
        prevAuth = System.getProperty("campx.internal.auth.enabled");
        System.setProperty("campx.internal.auth.enabled", "false");
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        SyntheticFixtureSource.setTestProfileOverride(Boolean.TRUE);

        rateLimiter = new Cadm07RateLimiter(60, 60_000L);
        Cadm07DomainService svc = new Cadm07DomainService(null);
        svc.setDbPermissionCheckEnabled(false);
        Cadm07Controller ctrl = new Cadm07Controller(svc, new GatewayHmacVerifier(), rateLimiter);
        server = new Cadm07Server(ctrl, 0);
        port = server.getPort();
        server.start();
    }

    @After
    public void tearDown() {
        if (server != null) server.stop();
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        SyntheticFixtureSource.clearTestProfileOverride();
        if (prevAuth == null) System.clearProperty("campx.internal.auth.enabled");
        else System.setProperty("campx.internal.auth.enabled", prevAuth);
    }

    @Test
    public void historyIsEnabledAndEvidenceRequiresPayload() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        HttpResp history = get("/api/v1/cadm/07/history", u, t, c, "R04");
        assertEquals(200, history.status);
        assertTrue(history.body.contains("historyEnabled"));
        assertTrue(history.body.contains("\"true\"") || history.body.contains("true"));

        HttpResp principalHistory = get("/api/v1/cadm/07/history", u, t, c, "R05");
        assertEquals(403, principalHistory.status);

        HttpResp evidence = req("POST", "/api/v1/cadm/07/evidence", "{}", u, t, c, "R04");
        assertEquals(400, evidence.status);

        HttpResp remediation = req("POST", "/api/v1/cadm/07/remediation", "{}", u, t, c, "R04");
        assertEquals(400, remediation.status);
    }

    @Test
    public void sourceNeverSelectsForeignAuditOrControlTables() throws Exception {
        File root = new File("src/main/java");
        assertTrue(root.exists());
        List<String> violations = new ArrayList<String>();
        collectViolations(root, violations);
        assertTrue("Forbidden SQL patterns: " + violations, violations.isEmpty());
    }

    @Test
    public void safeErrorsScrubSyntheticMarkers() {
        String raw = "leak " + SyntheticFixtureSource.MARKER_PREFIX + "001 and SQLException password=secret";
        String sanitized = Cadm07SafeErrors.sanitize(raw);
        assertFalse(Cadm07SafeErrors.containsSyntheticMarker(sanitized));
        assertFalse(sanitized.toLowerCase().contains("password"));
    }

    @Test
    public void serviceRateLimitAndMeasuredP95For25Results() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        List<Long> latencies = new ArrayList<Long>();
        for (int i = 0; i < 20; i++) {
            long s = System.nanoTime();
            HttpResp r = get("/api/v1/cadm/07/synthetic/audit/search?scenario=success&pageSize=25", u, t, c, "R04");
            assertEquals(200, r.status);
            latencies.add(Long.valueOf((System.nanoTime() - s) / 1_000_000L));
        }
        Collections.sort(latencies);
        long p95 = latencies.get((int) Math.ceil(0.95 * latencies.size()) - 1).longValue();
        System.out.println("CADM-07 Synthetic 25-row Search unit p95=" + p95 + "ms");
        assertTrue("Expected p95 <= 2000ms, got " + p95, p95 <= 2000L);

        boolean hit429 = false;
        for (int i = 0; i < 50; i++) {
            HttpResp r = get("/api/v1/cadm/07/synthetic/audit/search?scenario=success&pageSize=25", u, t, c, "R04");
            if (r.status == 429) {
                hit429 = true;
                assertTrue(r.body.contains("CADM07_RATE_LIMITED"));
                break;
            }
        }
        assertTrue("Expected HTTP 429 rate limit under burst", hit429);
    }

    @Test
    public void noSyntheticRowMarkersAppearInLogsOrErrors() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        HttpResp success = get("/api/v1/cadm/07/synthetic/audit/search?scenario=success", u, t, c, "R04");
        assertEquals(200, success.status);
        assertTrue(success.body.contains(SyntheticFixtureSource.MARKER_PREFIX));

        PrintStream origOut = System.out;
        PrintStream origErr = System.err;
        ByteArrayOutputStream capOut = new ByteArrayOutputStream();
        ByteArrayOutputStream capErr = new ByteArrayOutputStream();
        System.setOut(new PrintStream(capOut));
        System.setErr(new PrintStream(capErr));
        try {
            get("/api/v1/cadm/07/synthetic/audit/search?scenario=unavailable", u, t, c, "R04");
            req("POST", "/api/v1/cadm/07/evidence", "{}", u, t, c, "R04");
        } finally {
            System.setOut(origOut);
            System.setErr(origErr);
        }

        String logged = capOut.toString("UTF-8") + "\n" + capErr.toString("UTF-8");
        assertFalse("Log must not contain synthetic row marker", logged.contains(SyntheticFixtureSource.MARKER_PREFIX));
    }

    private static void collectViolations(File dir, List<String> violations) throws Exception {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                collectViolations(child, violations);
            } else if (child.getName().endsWith(".java")) {
                String content = new String(Files.readAllBytes(child.toPath()), StandardCharsets.UTF_8);
                String upper = content.toUpperCase();
                if (upper.contains("FROM AUDIT.EVENTS") || upper.contains("FROM SEC.CONTROLS")) {
                    violations.add(child.getPath());
                }
            }
        }
    }

    private static final class HttpResp {
        final int status;
        final String body;
        HttpResp(int status, String body) { this.status = status; this.body = body; }
    }

    private HttpResp get(String path, String u, String t, String c, String role) throws Exception {
        return req("GET", path, null, u, t, c, role);
    }

    private HttpResp req(String method, String path, String json, String u, String t, String c, String role) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + port + path).openConnection();
        conn.setRequestMethod(method);
        conn.setRequestProperty("X-User-Id", u);
        conn.setRequestProperty("X-Tenant-Id", t);
        conn.setRequestProperty("X-College-Id", c);
        conn.setRequestProperty("X-User-Role", role);
        if (json != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(json.getBytes("UTF-8"));
            }
        }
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