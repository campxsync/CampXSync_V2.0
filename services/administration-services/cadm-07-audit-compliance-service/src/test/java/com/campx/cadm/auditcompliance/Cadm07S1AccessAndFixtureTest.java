package com.campx.cadm.auditcompliance;

import com.campx.cadm.auditcompliance.allowlist.FirstReleaseAllowlist;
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
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm07S1AccessAndFixtureTest {

    private Cadm07Server server;
    private int port;
    private String prevAuth;

    @Before
    public void setUp() throws Exception {
        prevAuth = System.getProperty("campx.internal.auth.enabled");
        System.setProperty("campx.internal.auth.enabled", "false");
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        SyntheticFixtureSource.clearTestProfileOverride();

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
        if (prevAuth == null) System.clearProperty("campx.internal.auth.enabled");
        else System.setProperty("campx.internal.auth.enabled", prevAuth);
    }

    @Test
    public void emptyAllowlistDeniesAllEligibleRoles() throws Exception {
        FirstReleaseAllowlist.setTestOverrideAllowlist("");
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        for (String role : Arrays.asList("R04", "R05", "R08", "R31")) {
            HttpResp r = get("/api/v1/cadm/07/overview", u, t, c, role);
            assertEquals(403, r.status);
            assertTrue(r.body.contains("CADM07_ALLOWLIST_EMPTY"));
        }
    }

    @Test
    public void ineligibleRolesIncludingR36AreDenied() throws Exception {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R10,R31");
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        List<String> deniedRoles = Arrays.asList(
                "R01", "R02", "R03", "R07", "R24", "R28", "R34", "R35", "R36", "R38", "R39");
        for (String role : deniedRoles) {
            HttpResp r = get("/api/v1/cadm/07/overview", u, t, c, role);
            assertEquals("Expected 403 for " + role, 403, r.status);
            assertTrue(r.body.contains("CADM07_ROLE_NOT_ALLOWLISTED"));
        }

        HttpResp faculty = get("/api/v1/cadm/07/overview", u, t, c, "R10");
        assertEquals(200, faculty.status);
    }

    @Test
    public void syntheticFixtureIsolatedFromRealPathsAndRefusesProd() throws Exception {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        SyntheticFixtureSource.setTestProfileOverride(Boolean.TRUE);
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        HttpResp realSearch = get("/api/v1/cadm/07/audit/search?page=1&pageSize=25", u, t, c, "R04");
        assertEquals(200, realSearch.status);
        assertFalse(realSearch.body.contains(SyntheticFixtureSource.MARKER_PREFIX));
        assertFalse(realSearch.body.contains(SyntheticFixtureSource.AUDIT_EVENT_CODE));

        HttpResp syn = get("/api/v1/cadm/07/synthetic/audit/search?scenario=success&page=1&pageSize=25", u, t, c, "R04");
        assertEquals(200, syn.status);
        assertTrue(syn.body.contains(SyntheticFixtureSource.BANNER));
        assertTrue(syn.body.contains(SyntheticFixtureSource.MARKER_PREFIX));

        HttpResp overview = get("/api/v1/cadm/07/overview", u, t, c, "R04");
        assertEquals(200, overview.status);
        Map<String, Object> ov = SimpleJsonParser.parseObject(overview.body);
        assertEquals(Boolean.TRUE, ov.get("syntheticFixtureEnabled"));
        assertEquals(SyntheticFixtureSource.BANNER, ov.get("fixtureBanner"));
        assertFalse(((List<?>) ov.get("activeEntryPoints")).isEmpty());

        System.setProperty("campx.env", "production");
        try {
            SyntheticFixtureSource.isEnabled();
            fail("Expected production refusal");
        } catch (IllegalStateException ex) {
            assertTrue(ex.getMessage().contains("CADM07_FIXTURE_FORBIDDEN_IN_PROD"));
        } finally {
            System.clearProperty("campx.env");
        }
    }

    @Test
    public void clientDepartmentQueryIsRejected() throws Exception {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        HttpResp r = get("/api/v1/cadm/07/audit/search?departmentId=" + UUID.randomUUID(), u, t, c, "R04");
        assertEquals(403, r.status);
        assertTrue(r.body.contains("CADM07_DEPARTMENT_SCOPE_DENIED"));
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