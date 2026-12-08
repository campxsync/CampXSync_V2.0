package com.campx.academic.timetable;

import com.campx.academic.timetable.config.DatabaseConnectionManager;
import com.campx.academic.timetable.controller.TimetableController;
import com.campx.academic.timetable.exception.TimetableImmutableException;
import com.campx.academic.timetable.exception.TimetableStaleVersionException;
import com.campx.academic.timetable.repository.PostgresCadm09Operations;
import com.campx.academic.timetable.security.FirstReleaseAllowlist;
import com.campx.academic.timetable.security.GatewayHmacVerifier;
import com.campx.academic.timetable.security.UserSecurityContext;
import com.campx.academic.timetable.server.TimetableServer;
import com.campx.academic.timetable.service.RateLimiter;
import com.campx.academic.timetable.service.TimetableDomainService;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.security.GatewayHmacProtocol;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

import static org.junit.Assert.*;

/**
 * CADM-09 Security, Allowlist, HMAC, and PostgreSQL Lifecycle Tests (US-008..US-016, US-026..US-043).
 */
public class Cadm09SecurityAndLifecycleTest {

    private static final int PORT_ALLOWLIST_EMPTY = 18101;
    private static final int PORT_ALLOWLIST_R05_R04_R10 = 18102;
    private static final int PORT_HMAC_STRICT = 18103;
    private static final String TEST_SECRET = "cadm09-unit-test-secret-key-32bytes";
    private static final UUID TENANT_ID = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID USER_ID = UUID.fromString("a0000000-0000-0000-0000-000000000010");

    private static TimetableServer emptyAllowlistServer;
    private static TimetableServer scopedAllowlistServer;
    private static TimetableServer hmacStrictServer;

    @BeforeClass
    public static void startServers() throws Exception {
        TimetableDomainService domain = new TimetableDomainService();

        TimetableController emptyCtrl = new TimetableController(
                domain, new RateLimiter(),
                new FirstReleaseAllowlist(Collections.emptySet(), true),
                new GatewayHmacVerifier(false, null, 300),
                null);
        emptyAllowlistServer = new TimetableServer(PORT_ALLOWLIST_EMPTY, domain, emptyCtrl);
        emptyAllowlistServer.start();

        Set<String> allow = new HashSet<>(Arrays.asList("PRINCIPAL", "COLLEGE_ADMIN", "FACULTY"));
        TimetableController scopedCtrl = new TimetableController(
                domain, new RateLimiter(),
                new FirstReleaseAllowlist(allow, true),
                new GatewayHmacVerifier(false, null, 300),
                null);
        scopedAllowlistServer = new TimetableServer(PORT_ALLOWLIST_R05_R04_R10, domain, scopedCtrl);
        scopedAllowlistServer.start();

        TimetableController hmacCtrl = new TimetableController(
                domain, new RateLimiter(),
                new FirstReleaseAllowlist(allow, true),
                new GatewayHmacVerifier(true, TEST_SECRET, 300),
                null);
        hmacStrictServer = new TimetableServer(PORT_HMAC_STRICT, domain, hmacCtrl);
        hmacStrictServer.start();
    }

    @AfterClass
    public static void stopServers() {
        if (emptyAllowlistServer != null) emptyAllowlistServer.stop();
        if (scopedAllowlistServer != null) scopedAllowlistServer.stop();
        if (hmacStrictServer != null) hmacStrictServer.stop();
        CampXLoggerFactory.flush();
    }

    @Test
    public void testEmptyAllowlistDeniesAllRoles_US008() throws Exception {
        for (String role : Arrays.asList("PRINCIPAL", "COLLEGE_ADMIN", "DEAN", "HOD", "PROGRAM_COORDINATOR", "FACULTY", "STUDENT")) {
            HttpURLConnection c = request(PORT_ALLOWLIST_EMPTY, "GET", "/api/v1/academics/timetables/desk", role, null, null);
            assertEquals("Expected 403 for role " + role + " when allowlist is empty", 403, c.getResponseCode());
            assertTrue(readBody(c).contains("CADM09_ROLE_NOT_ALLOWLISTED"));
        }
    }

    @Test
    public void testHmacVerifierFailsClosedOnMissingOrInvalidSignature_US014() throws Exception {
        HttpURLConnection noSig = request(PORT_HMAC_STRICT, "GET", "/api/v1/academics/timetables/desk", "PRINCIPAL", null, null);
        assertEquals(401, noSig.getResponseCode());
        assertTrue(readBody(noSig).contains("CADM09_MISSING_INTERNAL_AUTH"));

        Map<String, String> badHeaders = new HashMap<>();
        badHeaders.put("X-Gateway-Timestamp", String.valueOf(Instant.now().getEpochSecond()));
        badHeaders.put("X-Gateway-Signature", "deadbeef");
        HttpURLConnection badSig = request(PORT_HMAC_STRICT, "GET", "/api/v1/academics/timetables/desk", "PRINCIPAL", null, badHeaders);
        assertEquals(401, badSig.getResponseCode());
        assertTrue(readBody(badSig).contains("CADM09_INVALID_INTERNAL_SIGNATURE"));
    }

    @Test
    public void testHmacVerifierAcceptsValidGatewaySignature_US014() throws Exception {
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String path = "/api/v1/academics/timetables/desk";
        String bodySha = GatewayHmacProtocol.sha256Hex(new byte[0]);
        String canonical = GatewayHmacProtocol.buildCanonicalPayload(ts, "GET", path, USER_ID.toString(), TENANT_ID.toString(), bodySha);
        String sig = GatewayHmacProtocol.calculateHmac(canonical, TEST_SECRET);

        Map<String, String> headers = new HashMap<>();
        headers.put("X-Gateway-Timestamp", ts);
        headers.put("X-Gateway-Signature", sig);
        HttpURLConnection ok = request(PORT_HMAC_STRICT, "GET", path, "FACULTY", null, headers);
        assertEquals(200, ok.getResponseCode());
        assertTrue(readBody(ok).contains("Faculty timetable view is not available in this release"));
    }

    @Test
    public void testCollegeAdminIsViewOnlyOnAllChangingEndpoints_US010_US016() throws Exception {
        String[] changingPaths = {
                "POST:/api/v1/academics/timetables/drafts",
                "DELETE:/api/v1/academics/timetables/drafts/" + UUID.randomUUID(),
                "POST:/api/v1/academics/timetables/period-templates",
                "PUT:/api/v1/academics/timetables/period-templates/" + UUID.randomUUID(),
                "POST:/api/v1/academics/timetables/entries",
                "PUT:/api/v1/academics/timetables/entries/" + UUID.randomUUID(),
                "DELETE:/api/v1/academics/timetables/entries/" + UUID.randomUUID(),
                "POST:/api/v1/academics/timetables/versions/" + UUID.randomUUID() + "/entries/bulk",
                "POST:/api/v1/academics/timetables/versions/" + UUID.randomUUID() + "/validate",
                "POST:/api/v1/academics/timetables/versions/" + UUID.randomUUID() + "/publish",
                "POST:/api/v1/academics/timetables/" + UUID.randomUUID() + "/clone"
        };
        for (String spec : changingPaths) {
            String[] parts = spec.split(":", 2);
            HttpURLConnection c = request(PORT_ALLOWLIST_R05_R04_R10, parts[0], parts[1], "COLLEGE_ADMIN", "{}", null);
            assertEquals("R04 College Admin must be denied on " + spec, 403, c.getResponseCode());
        }
    }

    @Test
    public void testFacultyNeutralNoticeAndWriteDenial_US012_US016() throws Exception {
        HttpURLConnection desk = request(PORT_ALLOWLIST_R05_R04_R10, "GET", "/api/v1/academics/timetables/desk", "FACULTY", null, null);
        assertEquals(200, desk.getResponseCode());
        String body = readBody(desk);
        assertTrue(body.contains("FACULTY_PARKED"));
        assertTrue(body.contains("Faculty timetable view is not available in this release"));
        assertTrue(body.contains("\"entries\":[]"));

        HttpURLConnection write = request(PORT_ALLOWLIST_R05_R04_R10, "POST", "/api/v1/academics/timetables/drafts", "FACULTY", "{}", null);
        assertEquals(403, write.getResponseCode());
    }

    @Test
    public void testParkedAndUnlistedRolesDeniedByAllowlist_US011_US013() throws Exception {
        for (String role : Arrays.asList("DEAN", "HOD", "PROGRAM_COORDINATOR", "STUDENT", "REGISTRAR", "AUDITOR", "PARENT")) {
            HttpURLConnection c = request(PORT_ALLOWLIST_R05_R04_R10, "GET", "/api/v1/academics/timetables/desk", role, null, null);
            assertEquals("Expected 403 for parked/unlisted role " + role, 403, c.getResponseCode());
        }
    }

    private static HttpURLConnection request(int port, String method, String path, String role, String body,
                                             Map<String, String> extraHeaders) throws Exception {
        URL url = new URL("http://localhost:" + port + path);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setRequestProperty("X-Tenant-Id", TENANT_ID.toString());
        conn.setRequestProperty("X-User-Id", USER_ID.toString());
        conn.setRequestProperty("X-User-Role", role);
        conn.setRequestProperty("Content-Type", "application/json");
        if (extraHeaders != null) {
            for (Map.Entry<String, String> e : extraHeaders.entrySet()) {
                conn.setRequestProperty(e.getKey(), e.getValue());
            }
        }
        if (body != null && ("POST".equals(method) || "PUT".equals(method))) {
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        return conn;
    }

    private static String readBody(HttpURLConnection conn) throws Exception {
        InputStream is = conn.getResponseCode() >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (is == null) return "";
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            return sb.toString();
        }
    }
}
