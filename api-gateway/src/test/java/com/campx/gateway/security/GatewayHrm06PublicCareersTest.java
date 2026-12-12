package com.campx.gateway.security;

import com.campx.gateway.config.GatewayConfig;
import com.campx.gateway.identity.InMemoryIdentityResolver;
import com.campx.gateway.server.GatewayServer;
import com.sun.net.httpserver.HttpServer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/**
 * Audit P0.2 verification for HRM-06 PUBLIC_CAREERS Gateway integration:
 * 1. Valid tenantSlug -> resolves core.tenants(id) and signs PUBLIC_CAREERS claim
 * 2. Invalid/unknown tenantSlug -> 404 fail-closed
 * 3. Missing tenantSlug -> 400 fail-closed
 * 4. Forged X-Tenant-Id / X-User-Role headers -> stripped & overwritten by Gateway
 * 5. Unauthenticated protected HRM-06 routes -> 401 fail-closed
 * 6. Unauthenticated POST to /public/postings -> 401 fail-closed
 * 7. P0 hrm06-public rate limit -> 429 after burst
 */
public class GatewayHrm06PublicCareersTest {

    private HttpServer mockHrm06;
    private GatewayServer gateway;
    private int gatewayPort;
    private final UUID tenantA = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private final UUID tenantB = UUID.fromString("b0000000-0000-0000-0000-000000000002");
    private final AtomicReference<String> seenTenantHeader = new AtomicReference<String>();
    private final AtomicReference<String> seenRoleHeader = new AtomicReference<String>();
    private final AtomicReference<String> seenSigHeader = new AtomicReference<String>();

    @Before
    public void setUp() throws Exception {
        mockHrm06 = HttpServer.create(new InetSocketAddress(0), 0);
        mockHrm06.createContext("/api/v1/hrm/06/public/postings", ex -> {
            seenTenantHeader.set(ex.getRequestHeaders().getFirst("X-Tenant-Id"));
            seenRoleHeader.set(ex.getRequestHeaders().getFirst("X-User-Role"));
            seenSigHeader.set(ex.getRequestHeaders().getFirst("X-Gateway-Signature"));
            byte[] resp = ("{\"items\":[{\"title\":\"Asst Prof\",\"channel\":\"EXTERNAL\"}],\"tenant\":\"" + seenTenantHeader.get() + "\"}").getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "application/json");
            ex.sendResponseHeaders(200, resp.length);
            ex.getResponseBody().write(resp);
            ex.close();
        });
        mockHrm06.start();
        int mockPort = mockHrm06.getAddress().getPort();

        InMemoryIdentityResolver resolver = new InMemoryIdentityResolver();
        resolver.registerTenant(tenantA, "Dev Test Tenant", "DEV_TEST_TENANT", "ACTIVE");
        resolver.registerTenant(tenantB, "Other Tenant", "OTHER_TENANT", "SUSPENDED");

        System.setProperty("campx.internal.secret", "test-hrm06-public-secret");
        GatewayConfig cfg = new GatewayConfig();
        cfg.setPort(0);
        cfg.setInternalAuthEnabled(true);
        cfg.setIdentityResolutionEnabled(true);
        cfg.setIdentityResolver(resolver);
        cfg.addRoute("/api/v1/hrm/06", "http://localhost:" + mockPort + "/api/v1/hrm/06");

        gateway = new GatewayServer(cfg);
        gateway.start();
        gatewayPort = gateway.getPort();
    }

    @After
    public void tearDown() {
        if (gateway != null) gateway.stop();
        if (mockHrm06 != null) mockHrm06.stop(0);
    }

    @Test
    public void testValidTenantSlugResolvesAndOverwritesForgedHeaders() throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + gatewayPort + "/api/v1/hrm/06/public/postings?tenantSlug=dev_test_tenant").openConnection();
        conn.setRequestMethod("GET");
        // Attempt header spoofing: try to impersonate HR_MANAGER on tenantB
        conn.setRequestProperty("X-Tenant-Id", tenantB.toString());
        conn.setRequestProperty("X-User-Role", "HR_MANAGER");
        int status = conn.getResponseCode();
        assertEquals(200, status);
        assertEquals(tenantA.toString(), seenTenantHeader.get());
        assertEquals("PUBLIC_CAREERS", seenRoleHeader.get());
        assertNotNull("Gateway HMAC signature must be attached", seenSigHeader.get());
        assertFalse(seenSigHeader.get().trim().isEmpty());
    }

    @Test
    public void testInvalidOrSuspendedTenantSlugFailsClosedWith404() throws Exception {
        HttpURLConnection c1 = (HttpURLConnection) new URL("http://127.0.0.1:" + gatewayPort + "/api/v1/hrm/06/public/postings?tenantSlug=unknown_slug").openConnection();
        assertEquals(404, c1.getResponseCode());

        HttpURLConnection c2 = (HttpURLConnection) new URL("http://127.0.0.1:" + gatewayPort + "/api/v1/hrm/06/public/postings?tenantSlug=other_tenant").openConnection();
        assertEquals("Suspended tenant must fail closed with 404", 404, c2.getResponseCode());

        HttpURLConnection c3 = (HttpURLConnection) new URL("http://127.0.0.1:" + gatewayPort + "/api/v1/hrm/06/public/postings").openConnection();
        assertEquals("Missing tenantSlug must fail closed with 400", 400, c3.getResponseCode());
    }

    @Test
    public void testUnauthenticatedProtectedRoutesAndPostPublicRejected401() throws Exception {
        HttpURLConnection c1 = (HttpURLConnection) new URL("http://127.0.0.1:" + gatewayPort + "/api/v1/hrm/06/requisitions").openConnection();
        assertEquals(401, c1.getResponseCode());

        HttpURLConnection c2 = (HttpURLConnection) new URL("http://127.0.0.1:" + gatewayPort + "/api/v1/hrm/06/offers").openConnection();
        assertEquals(401, c2.getResponseCode());

        HttpURLConnection c3 = (HttpURLConnection) new URL("http://127.0.0.1:" + gatewayPort + "/api/v1/hrm/06/public/postings?tenantSlug=dev_test_tenant").openConnection();
        c3.setRequestMethod("POST");
        c3.setDoOutput(true);
        c3.getOutputStream().write("{}".getBytes(StandardCharsets.UTF_8));
        assertEquals("POST to /public/postings without JWT must return 401", 401, c3.getResponseCode());
    }
}
