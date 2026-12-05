package com.campx.cadm.reporting;

import com.campx.cadm.reporting.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.reporting.controller.Cadm06Controller;
import com.campx.cadm.reporting.fixture.SyntheticStubSource;
import com.campx.cadm.reporting.security.CollegeScopeGuard;
import com.campx.cadm.reporting.security.GatewayHmacVerifier;
import com.campx.cadm.reporting.server.Cadm06Server;
import com.campx.cadm.reporting.service.Cadm06DomainService;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm06S4ExportScheduleAndLogTest {

    private Cadm06Server server;
    private int port;
    private String prevAuth;
    private Cadm06DomainService svc;

    @Before
    public void setUp() throws Exception {
        prevAuth = System.getProperty("campx.internal.auth.enabled");
        System.setProperty("campx.internal.auth.enabled", "false");
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        SyntheticStubSource.setTestProfileOverride(Boolean.TRUE);

        svc = new Cadm06DomainService(null);
        svc.setDbPermissionCheckEnabled(false);
        Cadm06Controller ctrl = new Cadm06Controller(svc, new GatewayHmacVerifier());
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
    public void exportGateAlwaysDeniesRealAndDefaultSynthetic() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        HttpResp r = req("POST", "/api/v1/cadm/06/reports/CADM06_TEST_SYNTHETIC_REPORT/export", "{}", u, t, c, "R04");
        assertEquals(403, r.status);
        assertTrue(r.body.contains("CADM06_EXPORT_DISABLED"));

        // Test-only policy override works only in tests when explicitly permitted
        CollegeScopeGuard.Scope scope = CollegeScopeGuard.resolve(u, t, c, "R04", null, null);
        Map<String, Object> allowed = svc.requestExport(scope, SyntheticStubSource.REPORT_CODE, true);
        assertEquals(Boolean.TRUE, allowed.get("exportPermitted"));
        assertEquals(Boolean.FALSE, allowed.get("payloadPersisted"));
    }

    @Test
    public void schedulesDisabledAndRefused() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        HttpResp getSched = req("GET", "/api/v1/cadm/06/schedules", null, u, t, c, "R04");
        assertEquals(200, getSched.status);
        assertTrue(getSched.body.contains("Scheduled reports are not enabled."));

        HttpResp postSched = req("POST", "/api/v1/cadm/06/schedules", "{\"cron\":\"0 0 * * *\"}", u, t, c, "R04");
        assertEquals(403, postSched.status);
        assertTrue(postSched.body.contains("CADM06_SCHEDULING_DISABLED"));
    }

    @Test
    public void noSyntheticRowMarkersAppearInLogsOrErrors() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        // Positive control: markers must appear in the API response payload first.
        HttpResp success = req("POST", "/api/v1/cadm/06/synthetic/run", "{\"scenario\":\"SUCCESS\"}", u, t, c, "R04");
        assertEquals(200, success.status);
        assertTrue(
                "Positive control failed: synthetic marker must appear in the API response before log-leak assertion",
                success.body.contains(SyntheticStubSource.MARKER_PREFIX));

        PrintStream origOut = System.out;
        PrintStream origErr = System.err;
        ByteArrayOutputStream capOut = new ByteArrayOutputStream();
        ByteArrayOutputStream capErr = new ByteArrayOutputStream();
        System.setOut(new PrintStream(capOut));
        System.setErr(new PrintStream(capErr));
        try {
            req("POST", "/api/v1/cadm/06/synthetic/run", "{\"scenario\":\"SUCCESS\"}", u, t, c, "R04");
            req("POST", "/api/v1/cadm/06/synthetic/run", "{\"scenario\":\"SOURCE_UNAVAILABLE\"}", u, t, c, "R04");
            req("POST", "/api/v1/cadm/06/synthetic/run", "{\"scenario\":\"TIMEOUT\"}", u, t, c, "R04");
            req("POST", "/api/v1/cadm/06/reports/CADM06_TEST_SYNTHETIC_REPORT/export", "{}", u, t, c, "R04");
        } finally {
            System.setOut(origOut);
            System.setErr(origErr);
        }

        String logged = capOut.toString("UTF-8") + "\n" + capErr.toString("UTF-8");
        assertFalse("Log must not contain synthetic row marker", logged.contains(SyntheticStubSource.MARKER_PREFIX));
    }

    private static final class HttpResp {
        final int status;
        final String body;
        HttpResp(int status, String body) { this.status = status; this.body = body; }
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
