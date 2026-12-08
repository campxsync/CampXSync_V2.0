package com.campx.cadm.auditcompliance;

import com.campx.cadm.auditcompliance.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.auditcompliance.contract.StubPublishedControlReadContract;
import com.campx.cadm.auditcompliance.contract.StubSharedAuditReadContract;
import com.campx.cadm.auditcompliance.controller.Cadm07Controller;
import com.campx.cadm.auditcompliance.fixture.SyntheticFixtureSource;
import com.campx.cadm.auditcompliance.security.GatewayHmacVerifier;
import com.campx.cadm.auditcompliance.server.Cadm07Server;
import com.campx.cadm.auditcompliance.service.Cadm07DomainService;
import com.campx.cadm.auditcompliance.util.SimpleJsonParser;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm07S2SearchChecklistTest {

    private Cadm07Server server;
    private int port;
    private String prevAuth;

    @Before
    public void setUp() throws Exception {
        prevAuth = System.getProperty("campx.internal.auth.enabled");
        System.setProperty("campx.internal.auth.enabled", "false");
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        SyntheticFixtureSource.setTestProfileOverride(Boolean.TRUE);
        StubSharedAuditReadContract.resetTestOverrides();
        StubPublishedControlReadContract.resetTestOverrides();

        Cadm07DomainService svc = new Cadm07DomainService(null);
        svc.setDbPermissionCheckEnabled(false);
        Cadm07Controller ctrl = new Cadm07Controller(svc, new GatewayHmacVerifier());
        server = new Cadm07Server(ctrl, 0);
        port = server.getPort();
        server.start();
    }

    @After
    public void tearDown() {
        if (server != null) server.stop();
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        SyntheticFixtureSource.clearTestProfileOverride();
        StubSharedAuditReadContract.resetTestOverrides();
        StubPublishedControlReadContract.resetTestOverrides();
        if (prevAuth == null) System.clearProperty("campx.internal.auth.enabled");
        else System.setProperty("campx.internal.auth.enabled", prevAuth);
    }

    @Test
    public void realPathsReturnExactEmptyMessagesAndNeverFixtures() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        HttpResp audit = get("/api/v1/cadm/07/audit/search", u, t, c, "R04");
        assertEquals(200, audit.status);
        Map<String, Object> auditMap = SimpleJsonParser.parseObject(audit.body);
        assertEquals(Cadm07DomainService.MSG_AUDIT_EMPTY, auditMap.get("message"));
        assertTrue(((List<?>) auditMap.get("items")).isEmpty());
        assertFalse(audit.body.contains(SyntheticFixtureSource.MARKER_PREFIX));

        HttpResp controls = get("/api/v1/cadm/07/controls", u, t, c, "R05");
        assertEquals(200, controls.status);
        Map<String, Object> ctlMap = SimpleJsonParser.parseObject(controls.body);
        assertEquals(Cadm07DomainService.MSG_CHECKLIST_EMPTY, ctlMap.get("message"));
        assertTrue(((List<?>) ctlMap.get("items")).isEmpty());
    }

    @Test
    public void unavailableRealSourcesReturn503WithExactMessages() throws Exception {
        StubSharedAuditReadContract.setRealPathUnavailable(true);
        StubPublishedControlReadContract.setRealPathUnavailable(true);
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        HttpResp audit = get("/api/v1/cadm/07/audit/search", u, t, c, "R04");
        assertEquals(503, audit.status);
        assertTrue(audit.body.contains(Cadm07DomainService.MSG_AUDIT_UNAVAILABLE));

        HttpResp controls = get("/api/v1/cadm/07/controls", u, t, c, "R04");
        assertEquals(503, controls.status);
        assertTrue(controls.body.contains(Cadm07DomainService.MSG_CHECKLIST_UNAVAILABLE));
    }

    @Test
    public void syntheticPagingDefault25AndHardCap100() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        HttpResp d = get("/api/v1/cadm/07/synthetic/audit/search?scenario=success", u, t, c, "R04");
        assertEquals(200, d.status);
        Map<String, Object> dm = SimpleJsonParser.parseObject(d.body);
        assertEquals(Integer.valueOf(25), Integer.valueOf(((Number) dm.get("pageSize")).intValue()));
        assertEquals(25, ((List<?>) dm.get("items")).size());

        HttpResp cap = get("/api/v1/cadm/07/synthetic/audit/search?scenario=success&pageSize=500", u, t, c, "R04");
        Map<String, Object> cm = SimpleJsonParser.parseObject(cap.body);
        assertEquals(Integer.valueOf(100), Integer.valueOf(((Number) cm.get("pageSize")).intValue()));
    }

    @Test
    public void unknownFilterParamsAreRejected() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        HttpResp r = get("/api/v1/cadm/07/audit/search?sqlWhere=1%3D1", u, t, c, "R04");
        assertEquals(400, r.status);
        assertTrue(r.body.contains("CADM07_UNKNOWN_FILTER"));
    }

    @Test
    public void syntheticScenariosCoverEmptyAndSuccessForChecklist() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        HttpResp empty = get("/api/v1/cadm/07/synthetic/controls?scenario=empty", u, t, c, "R08");
        assertEquals(200, empty.status);
        assertTrue(empty.body.contains(Cadm07DomainService.MSG_CHECKLIST_EMPTY));

        HttpResp ok = get("/api/v1/cadm/07/synthetic/controls?scenario=success", u, t, c, "R08");
        assertEquals(200, ok.status);
        assertTrue(ok.body.contains(SyntheticFixtureSource.CONTROL_CODE));
    }

    @Test
    public void appendOnlyMutationAttemptsReturn405Or404() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();
        String eventId = "00000000-0000-0000-0000-000000000099";

        HttpResp put = req("PUT", "/api/v1/cadm/07/audit/events/" + eventId, "{}", u, t, c, "R04");
        assertEquals(405, put.status);
        assertTrue(put.body.contains("CADM07_APPEND_ONLY"));

        HttpResp del = req("DELETE", "/api/v1/cadm/07/audit/events/" + eventId, null, u, t, c, "R04");
        assertEquals(404, del.status);
        assertTrue(del.body.contains("CADM07_APPEND_ONLY"));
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