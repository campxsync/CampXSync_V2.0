package com.campx.cadm.reporting;

import com.campx.cadm.reporting.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.reporting.controller.Cadm06Controller;
import com.campx.cadm.reporting.fixture.SyntheticStubSource;
import com.campx.cadm.reporting.registry.ApprovedReportRegistry;
import com.campx.cadm.reporting.registry.ReportDefinition;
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
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm06S3ControlsAndProhibitionsTest {

    private Cadm06Server server;
    private int port;
    private String prevAuth;
    private ApprovedReportRegistry registry;

    @Before
    public void setUp() throws Exception {
        prevAuth = System.getProperty("campx.internal.auth.enabled");
        System.setProperty("campx.internal.auth.enabled", "false");
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        SyntheticStubSource.setTestProfileOverride(Boolean.TRUE);

        registry = new ApprovedReportRegistry();
        registry.registerForTest(new ReportDefinition(
                "CR_TEST_PUB", "Published Test Report", "1.0", "Purpose",
                new HashSet<String>(Arrays.asList("R04", "R05")),
                "CADM-02", "contract://test", Arrays.asList("id"), "None",
                "COLLEGE", false, "INTERNAL", 2000L, 100, true, false, null));
        registry.registerForTest(new ReportDefinition(
                "CR_TEST_OWNER_OFF", "Owner Disabled Report", "1.0", "Purpose",
                new HashSet<String>(Arrays.asList("R04")),
                "CADM-02", "contract://test", Arrays.asList("id"), "None",
                "COLLEGE", false, "INTERNAL", 2000L, 100, true, true, null));

        Cadm06DomainService svc = new Cadm06DomainService(null, registry);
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
    public void enableDisableDefaultsDisabledAndRefusesOwnerDisabled() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        // Default disabled on dashboard (D-04)
        HttpResp dash0 = req("GET", "/api/v1/cadm/06/dashboard", null, u, t, c, "R04");
        assertEquals(200, dash0.status);
        assertTrue(((List<?>) SimpleJsonParser.parseObject(dash0.body).get("cards")).isEmpty());

        // Enable published report
        HttpResp en = req("POST", "/api/v1/cadm/06/catalogue/CR_TEST_PUB/enable", "{}", u, t, c, "R04");
        assertEquals(200, en.status);
        HttpResp dash1 = req("GET", "/api/v1/cadm/06/dashboard", null, u, t, c, "R04");
        assertEquals(1, ((List<?>) SimpleJsonParser.parseObject(dash1.body).get("cards")).size());

        // Arrangement + reset
        HttpResp arr = req("POST", "/api/v1/cadm/06/dashboard/arrangement",
                "{\"reportCode\":\"CR_TEST_PUB\",\"cardPosition\":3}", u, t, c, "R04");
        assertEquals(200, arr.status);
        HttpResp rst = req("POST", "/api/v1/cadm/06/dashboard/arrangement/reset", "{}", u, t, c, "R04");
        assertEquals(200, rst.status);

        // Cannot enable owner-disabled or unpublished report (US-030)
        HttpResp ownerOff = req("POST", "/api/v1/cadm/06/catalogue/CR_TEST_OWNER_OFF/enable", "{}", u, t, c, "R04");
        assertEquals(404, ownerOff.status);
        HttpResp unpub = req("POST", "/api/v1/cadm/06/catalogue/NON_EXISTENT/enable", "{}", u, t, c, "R04");
        assertEquals(404, unpub.status);
    }

    @Test
    public void tenCollegeAdminProhibitionsReturnNotFoundOrDenied() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        List<String> prohibited = Arrays.asList(
                "/api/v1/cadm/06/definitions",
                "/api/v1/cadm/06/definitions/CR_TEST_PUB",
                "/api/v1/cadm/06/metrics",
                "/api/v1/cadm/06/sql",
                "/api/v1/cadm/06/joins",
                "/api/v1/cadm/06/source-records",
                "/api/v1/cadm/06/roles",
                "/api/v1/cadm/06/cross-college",
                "/api/v1/cadm/06/export-policy",
                "/api/v1/cadm/06/schedules"
        );
        for (String path : prohibited) {
            HttpResp r = req("POST", path, "{}", u, t, c, "R04");
            assertTrue("Expected 404 or 403 for " + path + ", got " + r.status,
                    r.status == 404 || r.status == 403);
        }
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
