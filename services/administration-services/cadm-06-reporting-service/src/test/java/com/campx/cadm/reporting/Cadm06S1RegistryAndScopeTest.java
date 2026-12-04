package com.campx.cadm.reporting;

import com.campx.cadm.reporting.allowlist.FirstReleaseAllowlist;
import com.campx.cadm.reporting.controller.Cadm06Controller;
import com.campx.cadm.reporting.fixture.SyntheticStubSource;
import com.campx.cadm.reporting.registry.ApprovedReportRegistry;
import com.campx.cadm.reporting.registry.ParameterValidator;
import com.campx.cadm.reporting.registry.ReportDefinition;
import com.campx.cadm.reporting.security.CollegeScopeGuard;
import com.campx.cadm.reporting.security.GatewayHmacVerifier;
import com.campx.cadm.reporting.server.Cadm06Server;
import com.campx.cadm.reporting.service.Cadm06DomainService;
import com.campx.cadm.reporting.util.SimpleJsonParser;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm06S1RegistryAndScopeTest {

    private Cadm06Server server;
    private int port = 18113;
    private String prevAuth;

    @Before
    public void setUp() throws Exception {
        prevAuth = System.getProperty("campx.internal.auth.enabled");
        System.setProperty("campx.internal.auth.enabled", "false");
        FirstReleaseAllowlist.clearTestOverrideAllowlist();
        SyntheticStubSource.clearTestProfileOverride();

        Cadm06DomainService svc = new Cadm06DomainService(null);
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
    public void realRegistryShipsEmptyAndRefusesIncompleteDefinitions() {
        ApprovedReportRegistry reg = new ApprovedReportRegistry();
        assertTrue(reg.isEmpty());

        ReportDefinition missingTimeout = new ReportDefinition(
                "CR_BAD", "Bad", "1.0", "Purpose",
                new HashSet<String>(Arrays.asList("R04")),
                "CADM-02", "GET /api/v1/cadm/02/users",
                Arrays.asList("id"), "None", "COLLEGE", false, "INTERNAL",
                0L, 100, true, false, null);
        try {
            ApprovedReportRegistry.validate(missingTimeout);
            fail("Expected missing timeout refusal");
        } catch (IllegalArgumentException ex) {
            assertTrue(ex.getMessage().contains("executionTimeoutMs"));
        }

        ReportDefinition missingContract = new ReportDefinition(
                "CR_BAD2", "Bad2", "1.0", "Purpose",
                new HashSet<String>(Arrays.asList("R04")),
                "CADM-02", "",
                Arrays.asList("id"), "None", "COLLEGE", false, "INTERNAL",
                2000L, 100, true, false, null);
        try {
            ApprovedReportRegistry.validate(missingContract);
            fail("Expected missing contract refusal");
        } catch (IllegalArgumentException ex) {
            assertTrue(ex.getMessage().contains("publishedSourceContract"));
        }
    }

    @Test
    public void emptyAllowlistDeniesAllFourEligibleRolesAndEmptyCatalogueMessageReturned() throws Exception {
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        for (String role : Arrays.asList("R04", "R05", "R08", "R31")) {
            HttpResp r = get("/api/v1/cadm/06/available", u, t, c, role);
            assertEquals(403, r.status);
            assertTrue(r.body.contains("CADM06_ALLOWLIST_EMPTY"));
        }

        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        HttpResp ok = get("/api/v1/cadm/06/available", u, t, c, "R05");
        assertEquals(200, ok.status);
        Map<String, Object> parsed = SimpleJsonParser.parseObject(ok.body);
        assertEquals("No reports published for this scope.", parsed.get("emptyMessage"));
        assertTrue(((List<?>) parsed.get("items")).isEmpty());
    }

    @Test
    public void allElevenIneligibleRolesAreDenied() throws Exception {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        List<String> deniedRoles = Arrays.asList(
                "R01", "R02", "R03", "R07", "R10", "R24", "R28", "R34", "R35", "R38", "R39");
        for (String role : deniedRoles) {
            HttpResp r = get("/api/v1/cadm/06/overview", u, t, c, role);
            assertEquals("Expected 403 for " + role, 403, r.status);
            assertTrue(r.body.contains("CADM06_ROLE_NOT_ALLOWLISTED"));
        }
    }

    @Test
    public void syntheticFixtureIsolatedFromRealCatalogueAndRefusesProd() throws Exception {
        FirstReleaseAllowlist.setTestOverrideAllowlist("R04,R05,R08,R31");
        SyntheticStubSource.setTestProfileOverride(Boolean.TRUE);
        String u = UUID.randomUUID().toString();
        String t = UUID.randomUUID().toString();
        String c = UUID.randomUUID().toString();

        HttpResp avail = get("/api/v1/cadm/06/available", u, t, c, "R04");
        assertEquals(200, avail.status);
        assertFalse(avail.body.contains(SyntheticStubSource.REPORT_CODE));

        HttpResp syn = get("/api/v1/cadm/06/synthetic/definition", u, t, c, "R04");
        assertEquals(200, syn.status);
        assertTrue(syn.body.contains(SyntheticStubSource.BANNER));

        System.setProperty("campx.env", "production");
        try {
            SyntheticStubSource.isEnabled();
            fail("Expected production refusal");
        } catch (IllegalStateException ex) {
            assertTrue(ex.getMessage().contains("CADM06_FIXTURE_FORBIDDEN_IN_PROD"));
        } finally {
            System.clearProperty("campx.env");
        }
    }

    @Test
    public void parameterValidatorRejectsUnknownMalformedOutOfRangeAndInjection() {
        ReportDefinition def = SyntheticStubSource.definition();
        Map<String, Object> unknown = new LinkedHashMap<String, Object>();
        unknown.put("sqlWhere", "1=1");
        try {
            ParameterValidator.validate(def, unknown);
            fail("Expected unknown parameter rejection");
        } catch (ParameterValidator.ValidationException ignored) {}

        Map<String, Object> outOfRange = new LinkedHashMap<String, Object>();
        outOfRange.put("maxRows", "999");
        try {
            ParameterValidator.validate(def, outOfRange);
            fail("Expected out-of-range rejection");
        } catch (ParameterValidator.ValidationException ignored) {}

        Map<String, Object> injection = new LinkedHashMap<String, Object>();
        injection.put("academicYear", "2026; DROP TABLE cadm06.report_run_history;--");
        try {
            ParameterValidator.validate(def, injection);
            fail("Expected injection rejection");
        } catch (ParameterValidator.ValidationException ignored) {}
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
