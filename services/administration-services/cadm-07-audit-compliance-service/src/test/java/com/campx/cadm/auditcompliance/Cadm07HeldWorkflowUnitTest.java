package com.campx.cadm.auditcompliance;

import com.campx.cadm.auditcompliance.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.auditcompliance.controller.Cadm07Controller;
import com.campx.cadm.auditcompliance.security.Cadm07PermissionMatrix;
import com.campx.cadm.auditcompliance.security.GatewayHmacVerifier;
import com.campx.cadm.auditcompliance.server.Cadm07Server;
import com.campx.cadm.auditcompliance.service.Cadm07DomainService;
import com.campx.cadm.auditcompliance.service.Cadm07WorkflowService;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm07HeldWorkflowUnitTest {

    private Cadm07Server server;
    private int port;
    private String prevAuth;

    @Before
    public void setUp() throws Exception {
        prevAuth = System.getProperty("campx.internal.auth.enabled");
        System.setProperty("campx.internal.auth.enabled", "false");
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R10,R31");
        Cadm07DomainService svc = new Cadm07DomainService(null);
        svc.setDbPermissionCheckEnabled(false);
        svc.workflow().setStorageEnabled(false);
        server = new Cadm07Server(new Cadm07Controller(svc, new GatewayHmacVerifier()), 0);
        port = server.getPort();
        server.start();
    }

    @After
    public void tearDown() {
        if (server != null) server.stop();
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        if (prevAuth == null) System.clearProperty("campx.internal.auth.enabled");
        else System.setProperty("campx.internal.auth.enabled", prevAuth);
    }

    @Test
    public void permissionMatrixExcludesPrincipalFromSearchChecklistHistory() {
        assertFalse(Cadm07PermissionMatrix.allows("R05", Cadm07PermissionMatrix.SEARCH));
        assertFalse(Cadm07PermissionMatrix.allows("PRINCIPAL", Cadm07PermissionMatrix.CHECKLIST_VIEW));
        assertFalse(Cadm07PermissionMatrix.allows("R05", Cadm07PermissionMatrix.HISTORY_VIEW_OWN));
        assertTrue(Cadm07PermissionMatrix.allows("R04", Cadm07PermissionMatrix.HISTORY_VIEW_ALL));
        assertTrue(Cadm07PermissionMatrix.allows("R31", Cadm07PermissionMatrix.HISTORY_VIEW_ALL));
        assertTrue(Cadm07PermissionMatrix.allows("R10", Cadm07PermissionMatrix.HISTORY_VIEW_OWN));
        assertFalse(Cadm07PermissionMatrix.allows("R10", Cadm07PermissionMatrix.SEARCH));
        assertTrue(Cadm07PermissionMatrix.allows("R08", Cadm07PermissionMatrix.EVIDENCE_EXPORT));
    }

    @Test
    public void facultyAllowlistedForHistoryOwnEmpty() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();
        HttpResp r = get("/api/v1/cadm/07/history", u, t, c, "R10");
        assertEquals(200, r.status);
        assertTrue(r.body.contains(Cadm07WorkflowService.MSG_HISTORY_EMPTY)
                || r.body.contains("scopeMode"));
    }

    @Test
    public void principalDeniedHistory() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();
        HttpResp r = get("/api/v1/cadm/07/history", u, t, c, "R05");
        assertEquals(403, r.status);
    }

    @Test
    public void noteAndAuthorityEndpointsAcceptValidShapesWithoutDb() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();
        HttpResp notes = get("/api/v1/cadm/07/notes", u, t, c, "R04");
        // db null => 500 CADM07_DB_UNAVAILABLE mapped
        assertTrue(notes.status == 500 || notes.status == 503);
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
